---
title: "S4 Checkpoint 与重放验证"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 Checkpoint 与重放验证

## 1. 复用范围

- 复用原 `MysqlSaver`（`spring-ai-alibaba-graph-core:1.1.2.2` 的 `com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.MysqlSaver`），未新增依赖、未改表结构。
- 表结构沿用 S2 已建：`GRAPH_THREAD(thread_id PK, thread_name, is_released)` 与 `GRAPH_CHECKPOINT(checkpoint_id PK, thread_id FK ON DELETE CASCADE, node_id, next_node_id, state_data JSON, saved_at)`；`state_data` 为 `{"binaryPayload":"<base64 序列化流>"}`，金融结果继续以 step_N JSON String 进入该序列化流，兼容原路径。
- 测试使用真实 MySQL 8.0.46（库 `s4_checkpoint`，账号经环境变量 `S4_CHECKPOINT_DB_URL/USER/PASSWORD` 注入），测试通过新建 saver 实例模拟重启。

## 2. 验证结果（`FinancialCheckpointIntegrationTest`，4/4 PASS）

日志：`logs/checkpoint-it8.log`（`Tests run: 4, Failures: 0, Errors: 0`，BUILD SUCCESS，真实 MySQL）。

| 用户要求验证项 | 用例 | 结果与证据 |
| --- | --- | --- |
| State 序列化与反序列化 | `stateRoundTripSurvivesRestartWithExactDecimalStrings` | 写入金融 step_N 后新建 saver 读取，`1000000.00`/`400000.00`/`600000.00` 及证据/指纹字段原样恢复；金额保持十进制字符串不出 double |
| 人工审核暂停与恢复 | `graphPausesForHumanReviewAndResumesAfterRestart` | 真实图执行中断于 `HUMAN_FEEDBACK_NODE`（checkpoint next_node_id=HUMAN_FEEDBACK_NODE）；批准恢复后继续执行金融节点与报告，最终金额等于已验证指标；新增进程实例模拟重启后恢复 |
| 重启后恢复 | 同上（新建 saver + 新建编译图实例） | PASS |
| 重复执行 | `repeatedCheckpointWritesKeepTheLatestStepIndex` | 同 thread 多次写 checkpoint 后读取最新 step 索引推进正确，无错位 |
| 释放与历史 | `releaseHidesTheRunButKeepsHistoryRows` | `release` 后读取不可见（is_released=1），历史 checkpoint 行保留 |
| 金额精度 | 序列化往返 + 报告金额断言 | PASS（BigDecimal → toPlainString → String → 反序列化，全程无 double） |
| 步骤索引推进 | 恢复后执行轨迹断言 | `PLAN_CURRENT_STEP` 从 1 → 2 → Report，恢复后不重复执行已成功步骤 |

稳定性：对曾出现重放错乱的暂停/恢复用例连续运行 3 次，`STABILITY_1/2/3_EXIT=0`，每次 1 test 通过（`logs/checkpoint-stability-1/2/3.log`）。

## 3. 计划/输入指纹与“陈旧结果”防护

`ReportGeneratorNode` 金融路径在生成报告前重校验（`ReportFinancialRevalidationTest` 8/8 PASS）：

1. 计划位置：金融步骤存在且 `step_<N>` 存在、计划结构合法；
2. `plan_hash`：用规范化计划（步骤位置、工具、参数）重算，必须与 step 行记录的 `plan_hash` 一致，否则失败：计划已变化，禁止使用陈旧金融结果；
3. `input_hash`：重新加载授权数据（稳定排序 + 范围 + 数据源身份）重算，必须与记录一致，否则失败：授权数据已变化，请重新发起分析；
4. 金额重算：对指标重新计算并与存储行逐项比对，通过 `validateForReport`/适配器校验（含 M013 = M011 − M012），篡改金额即失败；
5. 能力/授权：重新校验能力开关与 Agent 授权，关闭或未授权即失败。

失败一律抛明确异常：不输出最终报告、不持久化草稿、不展示为成功。数据变化时 POC 允许终止当前分析并要求重新发起（未实现正式快照/自动回滚）。

## 4. 并发恢复与取消/断流

- 同 Thread 并发恢复（S4.7 要求）：`GraphServiceImpl` 为同一 graph run 维护活跃恢复集合；当第二路并发恢复到达时返回明确错误事件（"Concurrent human feedback resume rejected: this graph run is already executing."），不静默覆盖 checkpoint/结果；`GraphResumeConcurrencyTest` 2/2 PASS（并发拒绝、顺序恢复接受）。
- 取消/断流：`stopStreamProcessing` 路径清理活跃恢复标记；S4 未做实网客户端断流 E2E 演练（见 [S4-known-issues.md](S4-known-issues.md)），恢复/并发正确性由上述测试覆盖。

## 5. 上游缺陷最小修复（阻断 S4.7 验证）

- 现象：人工审核暂停后恢复偶发从错误节点重放（观察到从 `FEASIBILITY_ASSESSMENT_NODE`/`TABLE_RELATION_NODE` 开始，或再次停在 `PLAN_EXECUTOR_NODE` 造成重复执行），恢复轨迹与预期 `HUMAN_FEEDBACK_NODE → PLAN_EXECUTOR_NODE → step 执行` 不一致。
- 根因：`MysqlSaver` 读取用 `ORDER BY saved_at DESC` 选择“最新 checkpoint”，但默认 `saved_at TIMESTAMP` 精度为秒；同一轮执行中多个 checkpoint 共享同一秒，排序并列时选择不确定；`updateState(baseConfig, ...)` 在无 checkpointId 时可能更新到并列中的错误 checkpoint。
- 最小修复：`GraphServiceImpl.handleHumanFeedback` 在 `updateState` 前，从 `checkpointSaver.list(baseConfig)` 中筛选唯一 `next_node_id == HUMAN_FEEDBACK_NODE` 的 checkpoint 并显式固定其 id；无法唯一确定时退回框架默认行为（并记录 warn）。测试侧对应固定暂停 checkpoint 后 `updateState`。
- 边界：未改上游依赖、未改表结构、未整体重构；Checkpoint 仍不等同正式金融审计记录；该修复在 `S4-change-manifest.md` 中作为候选外必要修改披露。

## 6. 限制

- 未实现正式数据快照与自动回滚（按 POC 约束可终止并要求重新发起）。
- Checkpoint 不是金融审计记录，仅用于重放/恢复。
- 真实客户端取消/断流未 E2E 演练。
- 恢复测试依赖本机 MySQL 环境（S5 若迁移环境需准备等价库与账号凭据）。
