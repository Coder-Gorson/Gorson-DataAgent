---
title: S5 最终变更清单（相对固定基线）
stage: S5
status: completed
date: 2026-12-07
baseline_sha: 27e7baa85db868a7364a977031f8f705d5988f1c
experiment_workspace: D:/workspace/self_study/Gorson-DataAgent-poc
branch: poc/financial-node-integration
---

# S5 最终变更清单

## 1. 统计口径

- 基线：`27e7baa85db868a7364a977031f8f705d5988f1c`（官方固定 SHA）
- 变更位置：独立 POC 工程 `D:/workspace/self_study/Gorson-DataAgent-poc`（分支 `poc/financial-node-integration`，未提交）
- 统计：`git status --porcelain`（POC 工作树）→ 修改 15 个文件，新增 17 个文件（共 32 个文件，均在 `data-agent-management` 模块内；无 pom 依赖变更）
- 完整补丁：`evidence/S5/patches/s5-full.patch`（相对 27e7baa，32 个文件 diff，含新增文件全文）
- 正式工作区 `D:/workspace/self_study/Gorson-DataAgent` 源码未改动（仅 evidence/、target/ 交付与临时产物）

## 2. 修改文件（15）

| # | 文件 | 变更要点 |
| --- | --- | --- |
| 1 | `config/DataAgentConfiguration.java` | 注册 FinancialMetricNode、Graph 条件路由与金融执行边 |
| 2 | `constant/Constant.java` | 新增金融节点常量与工具名 |
| 3 | `dto/planner/ExecutionStep.java` | ToolParameters 增量扩展 financial_metrics 结构化参数 |
| 4 | `service/graph/GraphServiceImpl.java` | CR-02：human feedback 恢复唯一暂停点解析、并发恢复拒绝守卫、服务入口安全 |
| 5 | `service/langfuse/NodeIoRegistry.java` | 登记金融节点输入输出 |
| 6 | `workflow/node/PlanExecutorNode.java` | step_N 路由支持金融节点、白名单、失败不推进 |
| 7 | `workflow/node/PlannerNode.java` | 金融能力检查、结构化参数校验、普通/SQL-only 模式不启用金融 |
| 8 | `workflow/node/ReportGeneratorNode.java` | 金融报告缓冲渲染、引用校验、确定性金额表、SSE 兼容 |
| 9 | `resources/application.yml` | financial-poc 配置块（默认关闭、服务端授权） |
| 10 | `resources/prompts/planner.txt` | financial_metrics 协议说明与约束 |
| 11 | `test/.../prompt/PromptConstantTest.java` | 模板变量清单同步 |
| 12 | `test/.../service/graph/GraphServiceImplTest.java` | CR-02 恢复路径测试（+9） |
| 13 | `test/.../workflow/node/PlanExecutorNodeTest.java` | 金融路由测试 |
| 14 | `test/.../workflow/node/ReportGeneratorNodeTest.java` | 金融报告校验测试 |
| 15 | `test/.../orchestration/PlannerNodeTest.java` | 结构化参数校验测试 |

## 3. 新增文件（17）

### 3.1 生产代码（6）

| # | 文件 |
| --- | --- |
| 1 | `dto/financial/FinancialMetricRequest.java` |
| 2 | `dto/financial/FinancialMetricResult.java` |
| 3 | `properties/FinancialPocProperties.java` |
| 4 | `service/financial/FinancialMetricService.java` |
| 5 | `util/FinancialResultAdapter.java` |
| 6 | `workflow/node/FinancialMetricNode.java` |

### 3.2 测试代码（9）

| # | 文件 | 用例数 |
| --- | --- | --- |
| 1 | `service/financial/FinancialMetricServiceTest.java` | 40 |
| 2 | `util/FinancialResultAdapterTest.java` | 26 |
| 3 | `workflow/node/FinancialMetricNodeTest.java` | 8 |
| 4 | `service/graph/GraphResumeConcurrencyTest.java` | 2 |
| 5 | `workflow/FinancialGraphIntegrationTest.java` | 3 |
| 6 | `workflow/FinancialCheckpointIntegrationTest.java` | 4（需真实 MySQL，否则跳过） |
| 7 | `workflow/FinancialMixedPlanIntegrationTest.java` | 4 |
| 8 | `workflow/ReportFinancialRevalidationTest.java` | 8 |
| 9 | `workflow/FinancialGraphTestSupport.java`（复用夹具/断言工具） | — |

另有既有测试类（上表 11–15）中的新增用例（GraphServiceImplTest +9、Planner/PlanExecutor/ReportGenerator 金融分支用例等），计入修改文件而非新增文件。

### 3.3 测试资源（2）

- `resources/financial/transactions.csv`（5 笔 fixture，交易编号 T001–T005）
- `resources/financial/expected.json`（仅测试断言用，生产代码不读取）

### 3.4 与 S4.9 补丁的关系

- S5 相对 S4.9 的代码增量：`util/FinancialResultAdapter.java` 中报告归属校验的松弛（删除 code-token 冲突误报路径），使合法指标编码引用不再被误判为金额归属错配。
- 该变更已在 S4.9 CR-01 测试与 S5 用例 2 中验证；其余代码与 S4.9 交付补丁一致。

## 4. 无变更项（确认）

- 无 pom.xml / 依赖版本变更（无新增 Maven 依赖、无框架升级）
- 无数据库表结构变更；无新增数据库表
- 无 Graph State Key 新增（沿用 S3 结论）
- 无新增 Maven 模块
- 未修改正式工作区现有暂存文件
- 未提交、未推送

## 5. 相关证据

- S4 补丁：`evidence/S4/diffs/`
- S4.9 增量补丁：`evidence/S4.9/patches/s49-full.patch`（S4.9 收尾时生成）
- **S5 最终完整补丁：`evidence/S5/patches/s5-full.patch`**（相对基线 27e7baa，331,441 bytes，32 文件 diff，UTF-8/LF；`git apply --reverse --check` 通过；含 S5 的 `FinancialResultAdapter` 松弛）
- 变更统计与全量验证：`evidence/S5/S5-test-results.md`、`evidence/S5/logs/s5-final-verify.log`
