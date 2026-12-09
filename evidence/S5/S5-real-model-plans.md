---
title: S5 真实模型 Planner 输出与执行链路
stage: S5
date: 2026-12-07
evidence_dir: evidence/S5/real-model-plans
author: S5 execution agent
---

# S5 真实模型 Planner 与执行链路

本文件记录真实 SiliconFlow `deepseek-ai/DeepSeek-V3.2` 在 POC 后端上产生的 Planner 计划与 Graph 节点序列；原始 JSON/报告见 `evidence/S5/real-model-plans/`，原始 SSE 日志见 `evidence/S5/logs/`。

## 1. 用例 1：六指标金融分析

- 请求：六项指标（M001/M002/M011/M012/M013/M028）、期间 2026-01、口径 GROSS、币种 CNY、fixture POC-202601-v1。
- thread：`586bb84f-ddb2-4431-92b6-e0ed3c84d6df`
- 节点序列：

```text
IntentRecognitionNode -> EvidenceRecallNode -> QueryEnhanceNode -> SchemaRecallNode
  -> TableRelationNode -> FeasibilityAssessmentNode -> PlannerNode
  -> FinancialMetricNode -> ReportGeneratorNode
```

- Planner 计划（节选，完整见 `case1-six-metrics-plan.json`）：

```json
{
  "execution_plan": [
    {"step": 1, "tool_to_use": "FINANCIAL_METRIC_NODE",
     "tool_parameters": {"financial_metrics": {
       "metric_codes": ["M001","M002","M011","M012","M013","M028"],
       "period": "2026-01", "scope": "GROSS", "currency": "CNY",
       "fixture_id": "POC-202601-v1"}}},
    {"step": 2, "tool_to_use": "REPORT_GENERATOR_NODE"}
  ]
}
```

- 执行结果（`case1-six-metrics-resultset.json`）：M001=1500000.00、M002=400000.00、M011=1000000.00、M012=400000.00、M013=600000.00、M028=500000.00；证据 ids T001–T005。
- 报告（`case1-six-metrics-report.txt`）：Java 渲染的指标表 + 模型正文，`finalReportHasPlaceholder=false`。

## 2. 用例 2：单指标（M013）请求

- 请求：仅请求 `M013`（经营活动净现金流）。
- thread：`3699ff99-…`（见 `case2-single-metric-summary.json`）
- 真实 Planner 按服务端契约将单指标展开为 `M011+M012+M013`（净现金流需要其流入/流出分项），计划：

```json
{"financial_metrics": {"metric_codes": ["M011","M012","M013"], "period": "2026-01",
  "scope": "GROSS", "currency": "CNY", "fixture_id": "POC-202601-v1"}}
```

- 节点序列：`… -> PlannerNode -> FinancialMetricNode -> ReportGeneratorNode`。
- 首次失败与修复：CR-01 报告校验把证据编号 `T002` 误判为指标数值归属冲突；修复为 `FinancialResultAdapter.validatePlaceholderAttribution` 仅检查指标显示名标签、不再以任意指标编码 token 判定归属；adapter 26 测试通过后重跑通过（失败原始证据保留于 `case2-single-metric-failed-*`）。

## 3. 用例 3：混合计划（SQL → 金融 → Report）

- 请求：先查询 `poc_transaction` 交易明细（SQL），再计算六项金融指标并出报告。
- thread：`29a3d8d4-…`（见 `case3-mixed-plan-summary.json`）
- Planner 计划（`case3-mixed-plan-plan.json`）：

```json
{"execution_plan": [
  {"step": 1, "tool_to_use": "SQL_GENERATE_NODE"},
  {"step": 2, "tool_to_use": "FINANCIAL_METRIC_NODE",
   "tool_parameters": {"financial_metrics": {"metric_codes": ["M001","M002","M011","M012","M013","M028"],
     "period": "2026-01", "scope": "GROSS", "currency": "CNY", "fixture_id": "POC-202601-v1"}}},
  {"step": 3, "tool_to_use": "REPORT_GENERATOR_NODE"}
]}
```

- 实际节点序列：

```text
… -> PlannerNode -> SqlGenerateNode -> SemanticConsistencyNode -> SqlExecuteNode
  -> FinancialMetricNode -> ReportGeneratorNode
```

- 结果：SQL 步骤结果与金融步骤结果共存于 `step_1/step_2`（未互相覆盖），报告包含六指标确定性表格；`case3-mixed-plan-report.txt`。

## 4. 观察与限制

- 真实 LLM 的 `FeasibilityAssessmentNode` 判定存在波动：同一金融语句偶尔直接 END；标准六指标语句（含指标定义）稳定通过。多次真实调用均重试记录于 `S5-known-issues.md`。
- 计划约束（每个金融计划仅一个金融步骤、不得混入 Python、最后一步为 Report）由 Planner Prompt + Executor 白名单共同保证；真实输出符合约束。
