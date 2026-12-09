---
title: "S4 实施记录（环境、子阶段实现与设计决策）"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 实施记录

## 1. S4.1 实验环境准备

### 1.1 Git 与工作区

| 项目 | 记录 |
| --- | --- |
| 固定源码基线 | `27e7baa85db868a7364a977031f8f705d5988f1c`（origin/main） |
| 正式 dev 工作区 | `D:\workspace\self_study\Gorson-DataAgent`，HEAD `68494f10e59d6169167e564568b122fc24156079`（dev），含 17 个已暂存 POC 文档、未跟踪 `evidence/`、`docs/参考资料/`；**本阶段未修改正式工作区暂存文件** |
| 实验工作区 | `D:\workspace\self_study\Gorson-DataAgent\target\s4-worktree`，`git clone --no-checkout` 后 `checkout --detach 27e7baa`；`target/` 被仓库 `.gitignore` 忽略，正式工作区不出现追踪差异 |
| 实验工作区状态 | HEAD=固定 SHA；`HEAD^{tree}`=`f01d2b9add96b4eaf844b2b2767a6485f4717b24`，与正式工程基线树一致；`core.autocrlf=false`（LF 工作树）；开工时 `git status` clean |
| 未使用既有分支/Worktree 的原因 | 仓库只有 `dev`/`main` 两个分支，无 POC 分支、无既有 worktree；按 S4.1 要求在固定 SHA 上建立独立实验工作区 |
| 基线文件差异 | 基线追踪文件 735 个，实验工作区与固定 SHA 完全一致 |

基线构建前 `git status --porcelain` 为空；构建后 spotless 未重写任何文件（见 `logs/s4-full-verify-summary.txt` 中 "0 were changed to be clean"）。

### 1.2 工具链

| 项目 | 记录 |
| --- | --- |
| JDK | WSL2 `/usr/lib/jvm/java-21-openjdk-amd64`（OpenJDK 21；与 S2 已验证的 21.x 构建环境一致） |
| Maven | 3.9.15，`/mnt/d/apache-maven-3.9.15` |
| Maven settings | `/mnt/d/apache-maven-3.9.15/conf/settings-gorson.xml`（S2 已验证，未修改） |
| 本地仓库 | `/mnt/d/maven_repository_gorson`（预置依赖，未新增依赖） |
| 构建插件 | spotless 3.1.0（compile 阶段 apply，ratchetFrom `origin/main`，已 `git update-ref` 指向固定 SHA）；checkstyle 3.5.0；JaCoCo 0.8.12（report+check 绑定默认 verify） |
| 运行环境 | Windows 11 主机 + WSL2 Ubuntu；MySQL 8.0.46 容器（`mysql8`，127.0.0.1:3306）、Redis、ES 7.17 为 S2 同一环境 |
| S4 专用测试库 | `s4_checkpoint`（MySQL），账号 `s4_app`，仅用于 MysqlSaver 集成验证；通过环境变量 `S4_CHECKPOINT_DB_URL/USER/PASSWORD` 注入，不写入源码与文档 |
| 构建命令 | `wsl.exe -e bash -lc`：`export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 && mvn -s /mnt/d/apache-maven-3.9.15/conf/settings-gorson.xml -Dmaven.repo.local=/mnt/d/maven_repository_gorson clean verify` |

### 1.3 基线构建（S4 前）

固定 SHA 实验工作区 `mvn clean verify`：BUILD SUCCESS，**1712 tests, 0 failures, 0 errors, 0 skipped**，JaCoCo 通过，耗时约 7 分 28 秒（日志 `target/s4-logs/baseline-build.log`）。该 1712 项作为 S4 回归对照，非本阶段结论。

## 2. S4.2 金融指标服务

新增生产类（`data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/`）：

- `properties/FinancialPocProperties.java`：`@ConfigurationProperties(prefix = "spring.ai.alibaba.data-agent.financial-poc")`，`enabled` 默认 `false`；服务端配置授权 Agent（当前 POC 为 5）、数据源 id（3）、表 `poc_transaction`、账户 `POC_ACCOUNT_01`、期间 `2026-01`、口径 `GROSS`、币种 `CNY`、fixture `POC-202601-v1`、指标集合六项；提供 `isAgentAllowed/isDatasourceAllowed/isFinancialCapabilityAllowed/validateConfiguration/toRequest`；生产 Java 不硬编码任何授权值。
- `dto/financial/FinancialMetricRequest.java`：Jackson 显式 snake_case（`metric_codes/period/scope/currency/fixture_id`），内置六指标常量与 `SUPPORTED_METRIC_CODES`。
- `dto/financial/FinancialMetricResult.java`：`metric_code/value/currency/period/scope/evidence_ids/fixture_id/input_hash/plan_hash/schema_version`。
- `service/financial/FinancialMetricService.java`：纯计算与取数分离。

计算语义（VERIFIED，`FinancialMetricServiceTest`）：

| 指标 | 公式 | 期望值（POC fixture） | 证据交易编号 |
| --- | --- | --- | --- |
| M001 | Σ IN | 1500000.00 | T001,T002,T003 |
| M002 | Σ OUT | 400000.00 | T004,T005 |
| M011 | Σ IN + OPERATING | 1000000.00 | T001,T002 |
| M012 | Σ OUT + OPERATING | 400000.00 | T004,T005 |
| M013 | M011 − M012 | 600000.00 | T001,T002,T004,T005 |
| M028 | Σ IN + FINANCING | 500000.00 | T003 |

实现要点：

- 金额统一 `BigDecimal`，解析规则 `[0-9]+(\.[0-9]{1,2})?`，结果 `setScale(2)` 后 `toPlainString()`，全过程不经过 `double`。
- 取数使用固定只读 SQL（`transaction_id, transaction_date, account_id, direction, cash_flow_type, amount, description`），表名来自服务端配置；账户与期间在内存按授权范围过滤，范围外行计入 `excludedCount`；空结果（含全部范围外）抛 `EMPTY_INPUT` 失败，不产生半成品。
- 校验：重复 `transaction_id`、非法方向、未知现金流分类（除 OPERATING/INVESTING/FINANCING 外）、非法金额、非法日期、超过最大行数（1000）均明确失败。
- `inputHash` 覆盖稳定排序后的交易行、范围与数据源身份（datasourceId + schema + URL），`planHash` 覆盖规范化计划步骤位置、工具与参数；SHA-256 十六进制。
- 授权在服务入口重新校验：金融能力关闭、Agent 未授权、数据源未授权均拒绝；调用方传入的范围字段必须与服务器授权值一致。
- 纯计算路径 `compute(request, LoadedFinancialInput, planHash)` 不依赖 Spring/LLM/数据库，可脱库单测；测试断言金额读取自 `test/resources/financial/expected.json`，生产代码不读取 fixture、不含任何预期金额常量。

## 3. S4.3 Planner 协议扩展

- `ExecutionStep.ToolParameters` 增量新增可选字段 `@JsonProperty("financial_metrics") FinancialMetricRequest financialMetrics`；原 `instruction/summary_and_recommendations/sqlQuery` 保持，Lombok 构造参数变化已检查全部既有调用点（均为无参构造 + setter，安全）。
- `planner.txt` 新增 `# 规划规则` 第 8 条与 `## FINANCIAL_METRIC_NODE` 契约段，占位符 `{financial_tool_contract}`；契约文本由 `PlannerNode.buildFinancialToolContract(state)` 在金融能力开启且 Agent 获授权时生成（工具名、`financial_metrics` 字段、目标期间/口径/币种/fixture、单金融步骤/禁 Python/末步 Report 约束），关闭时传空字符串，原 Planner 行为不变。
- `PlanExecutorNode` 对计划执行严格校验：`validateFinancialMetricsJsonStrictness` 用 Jackson 树拒绝 `financial_metrics` 未知字段；`validateFinancialMetricParameters` 拒绝空列表、未知指标、重复指标、未授权范围；`validateFinancialPlan` 校验能力开关、授权 Agent、NL2SQL-only 模式、step 从 1 连续、禁止 Python、仅一个金融步骤、末步必须为 `REPORT_GENERATOR_NODE`。
- 失败消息统一以 `Validation failed:` 开头，写回 `PLAN_VALIDATION_ERROR` 与 repair 计数，复用原 Planner 修复循环（最多 2 次）。

## 4. S4.4 Graph 与 PlanExecutor 扩展

- `Constant.java`：新增 `FINANCIAL_METRIC_NODE = "FINANCIAL_METRIC_NODE"` 与 Flux 信封 key `FINANCIAL_METRIC_NODE_OUTPUT`。
- `DataAgentConfiguration`：`@EnableConfigurationProperties` 注册 `FinancialPocProperties`；`keyStrategyFactory` 增加信封 key（REPLACE）；`addNode` 注册 `FinancialMetricNode`；`PLAN_EXECUTOR_NODE` 条件映射新增 `FINANCIAL_METRIC_NODE → FINANCIAL_METRIC_NODE`；新增普通边 `FINANCIAL_METRIC_NODE → PLAN_EXECUTOR_NODE`。
- `NodeIoRegistry`：登记新节点输入键（`INPUT_KEY, AGENT_ID, PLANNER_NODE_OUTPUT, PLAN_CURRENT_STEP, SQL_EXECUTE_NODE_OUTPUT`）与输出键（`SQL_EXECUTE_NODE_OUTPUT, PLAN_CURRENT_STEP`），`FLUX_ENVELOPE_KEYS` 增加该信封 key；并通过 `NodeIoRegistryTest` 的源码 token 校验（节点类直接位于 `workflow/node`）。
- `PlanExecutorNode`：工具白名单增加 `FINANCIAL_METRIC_NODE`；能力/协议校验见 §3；`determineNextNode` 无需新 dispatch 类型（Tool 值即节点 id），不新增 Dispatcher。
- 实测拓扑：17 节点 / 39 展开边（详见 [S4-graph-integration.md](S4-graph-integration.md)）。普通 SQL、Python、Report 计划行为保持原状。

## 5. S4.5 结果适配器与状态回写

- `util/FinancialResultAdapter`：`toResultSetBO`/`toStepResultJson` 输出与原有 `ResultSetBO` 契约一致的 JSON（`column`/`data`/`errorMsg`，单元格全为字符串）；`parseStepResult`/`extractRows` 读回校验；`validateMetrics` 校验指标集合完整、金额十进制、M013 与 M011−M012 一致；`replaceMetricReferences` 只替换已校验值；`buildMetricSection` 确定性渲染指标与证据表；`METRIC_REFERENCE_PATTERN = \{\{metric:([A-Za-z0-9_]+)\}\}`。
- `workflow/node/FinancialMetricNode`：解析当前步骤参数 → 服务端授权校验 → `FinancialMetricService.calculate` → 适配器生成 step JSON → `mergeStepResult` 以 `new HashMap<>(existing)` 复制后写入 `step_N`（不覆盖 SQL/Python 其他步骤），同批写 `PLAN_CURRENT_STEP = currentStep + 1` 与 Flux 信封；SSE 用原 `ResultBO`/`DisplayStyleBO`（`table`）与 `TextType.RESULT_SET` 三段事件。失败时抛出/返回错误，不推进步骤、不写半成品。
- 未写 `SQL_RESULT_LIST_MEMORY`（金融结果不伪装成 SQL 结果列表）。

## 6. S4.6 ReportGenerator 扩展

- 保留原 `apply → generateReport → PromptHelper/llmService.callUser → SSE` 主调用链；普通计划走原流式路径（代码路径与单测行为未变）。
- 金融计划路径：识别计划中的 `FINANCIAL_METRIC_NODE` → 用原 report 提示词渲染并要求模型只使用 `{{metric:M011}}`/`{{metric:M012}}`/`{{metric:M013}}` 引用 → 对草稿做局部缓冲（`flux.collectList().block(600s)`）→ **报告前重校验**：步骤位置/step_N 存在、`plan_hash` 与规范化计划一致、`input_hash` 与重新加载的授权数据一致、重新计算六指标并与存储行逐项比对（含金额篡改检测）→ `replaceMetricReferences` 绑定已验证值 → `validateMonetaryValues` 拒绝未绑定货币值/未绑定小数金额 → 确定性追加指标与证据表 → 通过后才作为最终报告输出；任一步失败抛出明确异常，不输出、不持久化、不展示草稿。
- 首字延迟：金融报告接受缓冲导致的延迟（普通报告不受影响）；缓冲超时时限 600s。
- `promptConfigService.getOptimizationConfigs("report-generator", agentId)` 等原有机制复用。

## 7. S4.7 Checkpoint 与重放

- 复用原 `MysqlSaver`（`spring-ai-alibaba-graph-core:1.1.2.2`），未改表结构、未加业务表；`state_data` 继续为 JSON 包装的 base64 序列化字符串，金融结果通过 step_N JSON String 兼容。
- 恢复路径在报告生成前重新验证能力授权、计划指纹与输入指纹（见 §6），数据变化可明确终止当前分析并要求重新发起。
- 并发恢复：新增 `GraphServiceImpl` 同 run 活跃恢复集合，第二路并发恢复收到明确错误事件（"Concurrent human feedback resume rejected..."），不静默覆盖；顺序恢复保持可用。
- 上游缺陷最小修复：MysqlSaver 读取用 `saved_at DESC`，而默认 TIMESTAMP 精度为秒，同轮多 checkpoint 同秒导致“最新 checkpoint”不确定，人工审核恢复可能从错误节点重放（复现详见 [S4-checkpoint-verification.md](S4-checkpoint-verification.md)）。恢复时先解析唯一中断在 `HUMAN_FEEDBACK_NODE` 前的 checkpoint 并显式固定其 id，再 `updateState`；无法唯一确定时退回框架默认行为。未改上游依赖、未整体重构。

## 8. S4.8 测试实施

按用户指定顺序实施：纯计算单测 → DTO/授权 → Planner/Executor → Node 状态 → ResultSetBO 兼容 → 报告引用校验 → 受控模型原 Graph 集成 → MysqlSaver 恢复 → 普通 Agent 回归 → 完整 Maven verify。结果详见 [S4-test-results.md](S4-test-results.md)。

## 9. 设计决策摘要

| 决策 | 理由 |
| --- | --- |
| 方案 B：金融节点 + `FinancialResultAdapter` | 复用原 Graph/Planner/Executor/Report/SSE，改动集中且可回退；不新建独立 Graph/Planner/Runtime |
| step_N JSON String 而非领域对象入 State | 复用原 `SQL_EXECUTE_NODE_OUTPUT` 容器与反序列化路径，Checkpoint 无需新增可序列化类型 |
| 新增 1 个 Flux 信封 State Key | FluxUtil 每个节点输出需要一个已注册 key strategy 的信封 key，与既有两个信封同类；业务 State 字段零新增（测试证明必要） |
| 报告生成前重校验指纹并重算金额 | 避免恢复/重放直接使用陈旧金融结果；满足 S4.7 要求 |
| MysqlSaver 排序歧义以“固定暂停 checkpoint id”最小修复 | 阻断 S4.7 验证，属上游缺陷最小修补；不改依赖、不改表结构 |
| 并发恢复明确拒绝 | S4.7 允许并发不确定时拒绝，禁止静默覆盖 |
