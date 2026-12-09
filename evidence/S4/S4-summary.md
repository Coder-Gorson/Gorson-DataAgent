---
title: "S4 交付总结与评审入口（金融节点最小化扩展）"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 交付总结与评审入口

状态约定：VERIFIED＝本阶段实际命令/测试确认；OBSERVED＝已有运行证据但未在 S4 重跑；NOT_RUN＝未执行；PARTIAL＝受控验证通过但真实模型/浏览器验收留待 S5。

## 交付结论

本阶段在固定基线 `27e7baa85db868a7364a977031f8f705d5988f1c` 的独立实验工作区（`target/s4-worktree`，detached HEAD，tree `f01d2b9add96b4eaf844b2b2767a6485f4717b24`）内完成 DataAgent 深度二次开发路线：在原 Graph 中新增一个金融专业指标节点，复用原 Planner、PlanExecutor、Graph State、ResultSetBO/ResultBO、ReportGenerator、SSE 与前端链路，落地方案 B（FinancialResultAdapter）。

| 项目 | 结果 |
| --- | --- |
| 实际源码基线 | `27e7baa85db868a7364a977031f8f705d5988f1c`（detached HEAD，相对基线树无未记录改动） |
| 变更规模 | 30 个文件：14 修改 + 16 新增；`4940 insertions(+), 29 deletions(-)`；无删除文件 |
| Graph | 17 个业务节点、39 条展开边（6 普通边 + 32 展开条件边 + START 1 条），由集成测试实际核验，非引用预期值 |
| 六项指标 | M001=1500000.00、M002=400000.00、M011=1000000.00、M012=400000.00、M013=600000.00、M028=500000.00（BigDecimal，十进制字符串） |
| Planner 协议 | `ExecutionStep.tool_parameters` 增量结构化对象 `financial_metrics`（metric_codes/period/scope/currency/fixture_id） |
| Executor 路由 | 工具白名单 + Graph 条件映射加入 `FINANCIAL_METRIC_NODE`；金融节点普通回边 `→ PLAN_EXECUTOR`；金融计划只允许一个金融步骤且末步为 Report |
| State 回写 | 复用 `SQL_EXECUTE_NODE_OUTPUT.step_N` JSON 字符串 + `PLAN_CURRENT_STEP` 推进；复制后修改，不破坏其他步骤结果 |
| ReportGenerator | 主调用链、模型调用机制、结果聚合与 SSE 复用；金融计划局部缓冲 + `{{metric:M011}}` 引用校验 + Java 确定性渲染金额与证据表 |
| SSE 兼容性 | 沿用 `TextType.RESULT_SET`/`MARK_DOWN`、`ResultBO`/`DisplayStyleBO`、`FluxUtil`、`GraphResponse`；受控集成测试验证事件序列与最终结果映射 |
| Checkpoint | 复用 MysqlSaver（真实 MySQL 8），完成重启往返、人工审核暂停/恢复、重复执行、release 隐藏历史、计划/输入指纹重校验；同 run 并发恢复明确拒绝 |
| 测试 | 全量 `mvn clean verify` BUILD SUCCESS：surefire **1771 tests, 0 failures, 0 errors**；failsafe 集成 4 tests 全过；checkpoint 恢复稳定性 3/3；新测试 63 项 |
| 门禁 | checkstyle 0 violations；spotless 26 files clean / 0 changed；JaCoCo "All coverage checks have been met."（门禁未降低） |
| 提交 | 未提交、未推送、未合并；未进入 S5 |

## 与 S3 方案的偏差（均已在变更清单披露）

1. 新增 3 个候选外测试文件：`FinancialGraphTestSupport`（集成测试公共装配）、`ReportFinancialRevalidationTest`（报告前指纹/金额重校验）、`GraphResumeConcurrencyTest`（并发恢复拒绝）。
2. 额外修改 3 个候选外文件：`GraphServiceImpl`（同 run 并发恢复明确拒绝 + MysqlSaver 秒级排序歧义最小修复）、`NodeIoRegistry`（登记新节点 IO 契约）、`application.yml`（`financial-poc` 服务端授权配置段）。
3. 额外修改 `PromptConstantTest`：交易为 planner 模板变量契约清单新增 `financial_tool_contract`，断言强度不变（渲染后必须包含全部哨兵值且无残留占位符），属模板扩展的必然适配。
4. S3 候选中的 `FinancialRealModelAcceptanceIT` 未创建：真实模型验收属于 S5 范围，S4 仅做受控集成验证。

## 核心计划验证结果（受控模型 + 真实 MySQL）

| 计划 | 验证方式 | 结果 |
| --- | --- | --- |
| 金融 → Report | `FinancialGraphIntegrationTest#financialPlanRunsThroughTheOriginalGraphAndProducesAVerifiedReport` | VERIFIED（FINANCIAL_METRIC_NODE → REPORT_GENERATOR_NODE，报告金额 1000000.00/400000.00/600000.00 来自已校验指标） |
| SQL → 金融 → Report | 受控集成测试状态路径覆盖（金融结果与 SQL step_N 均写入 `SQL_EXECUTE_NODE_OUTPUT` 的 step_1/step_2） | PARTIAL（金融节点写回结构与 SQL step_N 一致已单测/集成验证；真实模型混合计划留 S5） |
| 金融 → SQL → Report | 计划执行器单测覆盖（`PlanExecutorNodeTest` 校验金融步骤后路由到 SQL_GENERATE_NODE） | PARTIAL（同上） |

## 当前 POC 验收状态（S4 视角）

| 编号 | 状态 | 说明 |
| --- | --- | --- |
| POC-01 / POC-02 | PASS（保持 S2 结论） | S2 基线，S4 未回退 |
| POC-03 | PARTIAL | Planner 协议扩展、校验与受控计划生成已验证；真实模型规划轨迹留 S5 |
| POC-04 | PARTIAL | Graph 注册 17 节点/39 边、原图轨迹已验证（受控模型），真实模型轨迹留 S5 |
| POC-05 | PARTIAL | Executor 路由、非法计划拒绝、能力关闭拒绝已验证 |
| POC-06 | PASS（计算层） | 六指标、金额变化、乱序、重复、非法金额、空结果、未知分类、未授权账户、M013 单独、经营净现金流为负均通过 |
| POC-07 | PARTIAL | step_N 回写、PLAN_CURRENT_STEP 推进、不覆盖其他步骤已验证 |
| POC-08 | PARTIAL | 原 ReportGenerator 主链复用、引用校验、错误拒绝已验证；浏览器展示留 S5 |
| POC-09 | NOT_RUN | 真实浏览器 SSE 渲染与真实模型端到端留 S5 |
| POC-10 | PASS（回归层） | 原有 1712 测试全部通过；普通 Agent/SQL-only 路径无回归 |

## 未验证事项（详见 S4-known-issues.md）

- 真实模型端到端（Planner/Report 真实调用）与浏览器/SSE 正式验收（S5）。
- 真实 `poc_transaction` 数据源链路的完整后端启动验证；S4 集成测试以受控 fixture + mock Accessor 覆盖（避免依赖未授权生产库）。
- 取消/断流的并发恢复 E2E 仅实现拒绝策略并有并发单测，未做真实客户端断流演练。
- 上游缺陷（人工审核超限 END 不匹配、Python fallback 未复位、SQL 提示词混入示例）未修复，S4 测试未证明其阻断本 POC。

## 进入 S5 条件

满足：S4 受控验收项全部通过，变更与证据齐备，且未改动正式 dev 工作区暂存文件。
不满足：真实模型/浏览器端到端尚未执行（属 S5 范围，不构成 S4 阻塞）。

结论：S4 完成，停止并等待技术评审；不自动进入 S5。

## 证据索引

| 内容 | 位置 |
| --- | --- |
| 实施记录 | [S4-implementation.md](S4-implementation.md) |
| 变更清单 | [S4-change-manifest.md](S4-change-manifest.md) |
| 测试结果 | [S4-test-results.md](S4-test-results.md) |
| Graph 集成 | [S4-graph-integration.md](S4-graph-integration.md) |
| Checkpoint 验证 | [S4-checkpoint-verification.md](S4-checkpoint-verification.md) |
| 回归 | [S4-regression.md](S4-regression.md) |
| 已知问题 | [S4-known-issues.md](S4-known-issues.md) |
| 代码差异补丁 | `changes/S4-code-diff.patch`（相对固定 SHA，含新增文件） |
| 差异统计/清单 | `changes/S4-diff-stat.txt`、`changes/S4-diff-name-status.txt` |
| 关键日志 | `logs/s4-full-verify-summary.txt`、`logs/checkpoint-it8.log`、`logs/checkpoint-stability-*.log` |
