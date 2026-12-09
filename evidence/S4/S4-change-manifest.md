---
title: "S4 变更清单（相对固定 SHA）"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 变更清单

变更基数：固定 SHA `27e7baa85db868a7364a977031f8f705d5988f1c`。
统计（含新增文件，`debug` 补丁见 `changes/S4-code-diff.patch`）：

```
30 files changed, 4940 insertions(+), 29 deletions(-)
```

- `changes/S4-code-diff.patch`：相对固定 SHA 的完整 unified diff（通过 `git add -N` 纳入未跟踪新文件，5500 行）。
- `changes/S4-diff-stat.txt`：逐文件行数统计。
- `changes/S4-diff-name-status.txt`：A/M 状态清单。

## 1. 修改文件（14）

| # | 文件 | 行数 | 改动内容 | 必要性 |
| --- | --- | --- | --- | --- |
| 1 | `data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/config/DataAgentConfiguration.java` | +12 / −0 | 注册 `FinancialPocProperties`；新增信封 key strategy；`addNode(FinancialMetricNode)`；新增金融节点回边；`PLAN_EXECUTOR_NODE` 条件映射加入金融目标 | S4.4 必需 |
| 2 | `.../constant/Constant.java` | +6 / −0 | 新增 `FINANCIAL_METRIC_NODE`、`FINANCIAL_METRIC_NODE_OUTPUT` | S4.4 必需 |
| 3 | `.../dto/planner/ExecutionStep.java` | +7 / −0 | `ToolParameters` 增量可选 `financial_metrics` 字段 | S4.3 必需 |
| 4 | `.../service/graph/GraphServiceImpl.java` | +90 / −4 | ① 同 run 并发人工审核恢复明确拒绝；② MysqlSaver 秒级排序歧义最小修复（恢复前固定暂停 checkpoint id） | S4.7 必需（额外修改，阻断项修复 + 并发拒绝策略） |
| 5 | `.../service/langfuse/NodeIoRegistry.java` | +11 / −1 | 登记金融节点输入/输出契约，信封 key 纳入 `FLUX_ENVELOPE_KEYS` | S4.4 配套（`NodeIoRegistryTest` 与运行期 IO 契约） |
| 6 | `.../workflow/node/PlanExecutorNode.java` | +198 / −5 | 工具白名单加入金融节点；金融计划校验（能力/授权/严格字段/连续 step/禁 Python/单金融步骤/末步 Report）；构造器注入 `FinancialPocProperties` | S4.3 / S4.4 必需 |
| 7 | `.../workflow/node/PlannerNode.java` | +53 / −2 | 注入 `FinancialPocProperties`；Planner Prompt 增加 `financial_tool_contract` 参数；能力关闭/AI 未授权时不暴露金融工具 | S4.3 必需 |
| 8 | `.../workflow/node/ReportGeneratorNode.java` | +273 / −21 | 金融计划识别、局部缓冲、报告前重新校验（步骤/planHash/inputHash/重算金额/篡改检测）、`{{metric:...}}` 绑定、未绑定货币值拒绝、确定性指标与证据表；普通报告路径保持原流式 | S4.6 必需 |
| 9 | `.../resources/application.yml` | +20 / −0 | `spring.ai.alibaba.data-agent.financial-poc` 服务端授权配置（默认 `enabled=false`，授权 Agent 5/数据源 3、表/账户/期间/口径/币种/fixture/六指标） | S4.2 授权必需（额外修改，S3 候选未列） |
| 10 | `.../resources/prompts/planner.txt` | +5 / −1 | 规划规则第 8 条 + `## FINANCIAL_METRIC_NODE` 契约段（占位符 `{financial_tool_contract}`） | S4.3 必需 |
| 11 | `.../test/.../prompt/PromptConstantTest.java` | +1 / −1 | planner 模板变量契约清单新增 `financial_tool_contract`（断言强度不变，属模板扩展适配） | 模板变量变更的回归适配（额外修改，S3 候选未列） |
| 12 | `.../test/.../workflow/node/PlanExecutorNodeTest.java` | +2 / −1 | 构造器适配（注入 `FinancialPocProperties`） | S4.3 构造器变化 |
| 13 | `.../test/.../workflow/node/ReportGeneratorNodeTest.java` | +7 / −4 | 构造器适配（新增 Service/Properties 参数） | S4.6 构造器变化 |
| 14 | `.../test/.../workflow/node/orchestration/PlannerNodeTest.java` | +2 / −1 | 构造器适配（注入 `FinancialPocProperties`） | S4.3 构造器变化 |

## 2. 新增文件（16）

### 生产代码（6）

| # | 文件 | 行数 | 说明 |
| --- | --- | --- | --- |
| 1 | `.../workflow/node/FinancialMetricNode.java` | 145 | 金融指标节点：步骤/授权校验、服务调用、step_N 回写、PLAN_CURRENT_STEP 推进、原 SSE 结果事件 |
| 2 | `.../service/financial/FinancialMetricService.java` | 580 | 固定只读 SQL 取数、BigDecimal 六指标计算、输入校验、inputHash/planHash、服务端授权复校验 |
| 3 | `.../dto/financial/FinancialMetricRequest.java` | 73 | 结构化 `financial_metrics` 协议 DTO（snake_case，六指标常量） |
| 4 | `.../dto/financial/FinancialMetricResult.java` | 73 | 指标结果 DTO（金额十进制字符串，含证据与指纹字段） |
| 5 | `.../util/FinancialResultAdapter.java` | 465 | ResultSetBO 兼容适配、step JSON、指标校验、报告引用绑定/货币值校验/确定性渲染 |
| 6 | `.../properties/FinancialPocProperties.java` | 184 | 金融 POC 服务端授权配置（默认关闭） |

### 测试代码（7）

| # | 文件 | 行数 | 说明 |
| --- | --- | --- | --- |
| 7 | `.../service/financial/FinancialMetricServiceTest.java` | 514 | 24 项纯计算/校验/授权测试 |
| 8 | `.../workflow/node/FinancialMetricNodeTest.java` | 240 | 8 项节点状态回写与拒绝测试 |
| 9 | `.../util/FinancialResultAdapterTest.java` | 287 | 14 项适配器与报告引用校验测试 |
| 10 | `.../workflow/FinancialGraphIntegrationTest.java` | 516 | 3 项原 Graph 受控集成（拓扑 17/39、金融计划报告、能力关闭拒绝） |
| 11 | `.../workflow/FinancialCheckpointIntegrationTest.java` | 382 | 4 项 MysqlSaver 真实 MySQL 恢复测试 |
| 12 | `.../workflow/ReportFinancialRevalidationTest.java` | 266 | 8 项报告前指纹/金额重校验测试（候选外新增） |
| 13 | `.../workflow/FinancialGraphTestSupport.java` | 349 | 受控集成测试公共装配（原节点/stub 边界/MockLlm）（候选外新增） |
| 14 | `.../service/graph/GraphResumeConcurrencyTest.java` | 163 | 2 项并发恢复拒绝测试（候选外新增） |

### 测试资源（2）

| # | 文件 | 行数 | 说明 |
| --- | --- | --- | --- |
| 15 | `.../test/resources/financial/transactions.csv` | 6 | POC 五笔流水 fixture（T001–T005） |
| 16 | `.../test/resources/financial/expected.json` | 32 | 六指标期望值与证据交易编号，仅测试断言使用 |

## 3. 与 S3 候选清单的差异

S3 候选：14 新增（6 生产 Java + 6 测试 Java + 2 测试资源）＋ 11 修改（6 既有 Java + 1 模板 + 4 既有测试）。

| 差异 | 明细 | 原因 |
| --- | --- | --- |
| 候选新增未创建 1 | `FinancialRealModelAcceptanceIT.java` | 真实模型验收留 S5，S4 禁止等同端到端 PASS |
| 候选修改未创建 1 | `DataAgentConfigurationTest.java` | 图装配签名未变，测试无需改动（已通过） |
| 额外新增 3 | `FinancialGraphTestSupport.java`、`ReportFinancialRevalidationTest.java`、`GraphResumeConcurrencyTest.java` | 受控原 Graph 集成需要装配支持；S4.6/S4.7 新增必须验证项 |
| 额外修改 3 | `GraphServiceImpl.java`、`NodeIoRegistry.java`、`application.yml` | 并发恢复拒绝与 MysqlSaver 排序歧义修复、节点 IO 契约登记、服务端授权配置 |
| 额外修改 1 | `PromptConstantTest.java` | planner 模板新增变量后的模板契约清单适配，非断言弱化 |

合计实际：**14 修改 + 16 新增 = 30 文件**，与候选差额（+3 修改、+3 新增、−1 新增未创建、−1 修改未创建）已全部披露。

## 4. 保护约束核验

| 约束 | 核验结果 |
| --- | --- |
| 未创建独立金融 Graph / Planner / Agent Runtime / 前端 | 满足：仅新增节点与复用现有 Graph 装配 |
| 未新增数据库业务表 | 满足：仅框架 MysqlSaver 既有 `GRAPH_THREAD`/`GRAPH_CHECKPOINT`（S2 建库表结构不变）；测试用 `s4_checkpoint` 库为运行环境准备，不属业务表 |
| 未新增 Maven 依赖 / 模块 | 满足：`pom.xml` 无改动，`git diff` 无 pom 变更 |
| 未新增业务 Graph State Key | 仅新增 1 个 Flux 信封 key `FINANCIAL_METRIC_NODE_OUTPUT`（与既有 2 个信封同类，NodeIoRegistry 测试要求），业务状态字段零新增 |
| 未修改数据库物理外键策略 | 满足 |
| 未升级框架依赖 / 未删除中间件 | 满足：`spring-ai-alibaba-graph-core:1.1.2.2` 原样 |
| 未修改正式工作区暂存文件 | 满足：所有改动只在 `target/s4-worktree`（被 `.gitignore` 忽略） |
| 未输出真实密码/API Key | 满足：文档不含凭据；测试凭据经环境变量注入 |
| 未提交/推送/自动进入 S5 | 满足：实验工作区无 commit 操作；本阶段完成即停止 |
