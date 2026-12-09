---
title: S5 人工审核与 Checkpoint 恢复验证
stage: S5
date: 2026-12-07
evidence_dir: evidence/S5/checkpoint-verification
author: S5 execution agent
---

# S5 人工审核与 Checkpoint 恢复验证

真实后端（MysqlSaver + MySQL `dataagent_poc_mgmt`）+ 真实模型下，验证计划执行暂停、人工批准恢复、重新计算与拒绝重复恢复。原始 SSE 事件：`evidence/S5/logs/s5-hf-01-start.log`、`s5-hf-01-resume.log`、`s5-hf-mut3-start.log`、`s5-hf-mut3-resume.log`。

## 1. 用例 4：人工审核暂停 → 批准 → 恢复

| 步骤 | 观察 |
| --- | --- |
| 首次请求 | `graph/chat`，`humanFeedback=true`；计划 2 步（金融 + Report） |
| 暂停 | `GRAPH_THREAD` 中 thread 存在且 `is_released=0`；`GRAPH_CHECKPOINT` 最新 checkpoint 为 `PLAN_EXECUTOR_NODE -> HUMAN_FEEDBACK_NODE` |
| 批准恢复 | 同 thread 再次请求 `humanFeedback=true`、`humanFeedbackContent=同意执行计划`、`rejectedPlan=false` |
| 恢复执行 | 节点序列 `FinancialMetricNode -> ReportGeneratorNode`，不再重复 Planner |
| 结果 | 六指标值正确（1500000.00 / 400000.00 / 1000000.00 / 400000.00 / 600000.00 / 500000.00），报告无 `{{metric:...}}` 残留 |
| 状态收尾 | 恢复完成后 `GRAPH_THREAD.is_released=1` |

证据：`checkpoint-verification/case4-human-review-resume-resultset.json`、`case4-human-review-resume-report.txt`、`case4-human-review-resume-summary.json`。

## 2. 用例 4 补充：重复恢复必须明确拒绝

在用例 4 恢复完成后，再次对同一 thread 提交恢复请求，服务端返回明确拒绝事件且不产生任何金融结果：

```text
Human feedback resume rejected: no checkpoint exists for graph run <thread>; the run
may have completed, been released or expired
```

验证了 CR-02 的“缺失暂停点 → 明确拒绝”语义（不再回退默认排序、不再静默复用旧结果），普通执行路径未受影响。

## 3. 用例 5：暂停后输入数据变化 → 恢复时重新计算

| 步骤 | 观察 |
| --- | --- |
| 暂停 | thread `7623587a-5cbf-494c-aacb-d041c11a04ff` 暂停于 `PLAN_EXECUTOR_NODE -> HUMAN_FEEDBACK_NODE`（`is_released=0`） |
| 数据变异 | 暂停期间将 `poc_transaction.T002` 由 `200000.00` 改为 `250000.00` |
| 恢复 | 批准恢复后金融节点重新读取数据并计算 |
| 结果 | M001=1550000.00、M011=1050000.00、M013=650000.00；报告出现新值，未出现任何陈旧值（1500000.00） |
| 还原 | 恢复验证后立即还原 `T002=200000.00`，5 行 fixture 复核一致 |

证据：`checkpoint-verification/case5-mutation-resume-resultset.json`、`case5-mutation-resume-report.txt`、`case5-mutation-resume-summary.json`。

## 4. 结论

- 真实 Checkpoint 持久化、暂停/恢复、恢复时重新校验输入指纹、完成释放、重复恢复拒绝均按设计工作。
- 恢复路径使用 CR-02 唯一暂停点识别（`resolveHumanFeedbackCheckpoint`），未出现错序重放。
- 本轮未执行“同 Thread 并发恢复”的真实浏览器并发（仅服务级单测 `GraphServiceImplTest` 覆盖），列为 S5 已知限制。
