---
title: "S4 回归验证"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 回归验证

## 1. 基线对照

| 阶段 | 测试数（surefire） | 失败/错误/跳过 | 日志 |
| --- | --- | --- | --- |
| S2 历史基线（WSL2，固定 SHA） | 1712 | 0 / 0 / 0 | S2 证据（保持历史结论，S4 不引用为本次通过） |
| S4 开工基线（实验工作区，固定 SHA） | 1712 | 0 / 0 / 0 | `target/s4-logs/baseline-build.log` |
| S4 最终全量 verify | **1771** | 0 / 0 / 0 | `target/s4-logs/s4-full-verify.log` |

1771 − 59（S4 新增 surefire 测试）= 1712，与基线完全一致；**没有删除原有测试、没有跳过测试、没有降低 JaCoCo 门禁、没有修改原测试断言以获取通过**。

## 2. 原有测试改动情况（4 个文件）

| 文件 | 改动 | 是否影响断言 |
| --- | --- | --- |
| `PlannerNodeTest` | 构造器注入 `FinancialPocProperties`（2 行） | 否，断言未变 |
| `PlanExecutorNodeTest` | 构造器注入 `FinancialPocProperties`（2 行） | 否，断言未变 |
| `ReportGeneratorNodeTest` | 构造器新增 `FinancialMetricService`/`FinancialPocProperties` 参数（7+/4−） | 否，断言未变 |
| `PromptConstantTest` | planner 模板变量契约清单追加 `financial_tool_contract`（1 行） | 断言强度不变：仍要求渲染包含全部哨兵值且不残留任何占位符；该清单必须与 planner.txt 同步，属于模板扩展的契约适配 |

未新增 `@Disabled`、未使用 `skipTests`/`maven.test.skip`、未修改 surefire/failsafe 配置、未修改 JaCoCo 阈值。

## 3. 普通 Agent / SQL / Python / Report 回归

以下既有测试类在最终 verify 中全部通过（数量取自 surefire 日志）：

| 范围 | 测试类（节选） | 结果 |
| --- | --- | --- |
| Planner / Executor / 图装配 | `PlannerNodeTest` 8、`PlanExecutorNodeTest` 18、`DataAgentConfigurationTest` 2、`DataAgentConfigurationTest`（编译配置）2 | PASS |
| SQL 生成/执行/语义一致性 | `SqlGenerateNodeTest` 16、`SqlExecuteNodeTest` 15、`SemanticConsistencyNodeTest` 9 | PASS |
| Python | `PythonGenerateNodeTest` 9、`PythonExecuteNodeTest` 10、`PythonAnalyzeNodeTest` 7 | PASS |
| 报告（普通路径） | `ReportGeneratorNodeTest` 8（普通报告流式路径未改） | PASS |
| 人工反馈 / 图谱服务 | `HumanFeedbackNodeTest` 8、`GraphServiceImplTest` 20（含并发守卫回归） | PASS |
| 其他 1600+ 既有测试 | 全量 verify | PASS |

能力默认关闭（`financial-poc.enabled=false`）时：Planner 契约段传空字符串（不向模型暴露金融工具）、Executor 对非金融计划走原逻辑；普通 Agent 计划与 SQL-only 模式行为不变。

## 4. 行为差异审计（仅金融计划新行为）

| 场景 | 变更前 | 变更后 |
| --- | --- | --- |
| 普通 SQL/Python/Report 计划 | 原行为 | 不变（同代码路径，测试通过） |
| 金融能力关闭时收到金融计划 | 不可能出现（无金融工具） | 显式拒绝并给出 Validation failed 证据（S4.3/5 要求） |
| 金融计划（能力开启） | 不存在 | 新路径：Executor 校验 → 金融节点计算/回写 → Report 缓冲校验渲染 |
| 人工审核恢复 | 原行为（存在上游排序不确定性） | 增加“固定暂停 checkpoint id”最小修复与并发拒绝，其余语义不变 |
| Prompt 模板 | 原 planner 变量 | 新增 1 个变量，原变量与输出约束保留 |

## 5. 正式工作区保护

- 正式工作区 `D:\workspace\self_study\Gorson-DataAgent`：17 个已暂存 POC 文档、未跟踪参考资料、S2/S3 证据均未改动；S4 仅新增 `evidence/S4/` 目录与新日志归档。
- 所有代码改动位于 `target/s4-worktree`（被 `.gitignore` 忽略），未提交、未推送。
- 全量 verify 后 `git status` 与变更清单一致（14 M + 16 新增），spotless 未产生额外重写。
