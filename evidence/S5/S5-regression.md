---
title: S5 权限失败与普通链路回归
stage: S5
date: 2026-12-07
author: S5 execution agent
---

# S5 权限失败路径与普通链路回归

## 1. 用例 6：金融能力关闭 / SQL-only 模式

| 子场景 | 配置 | 观察 |
| --- | --- | --- |
| 能力关闭 | 第二实例 8066，`FINANCIAL_POC_ENABLED=false` | 金融六指标查询止于 `FeasibilityAssessmentNode -> END`，**未创建**计划、**未出现** `FinancialMetricNode`；不返回半成品结果 |
| SQL-only | 8065，请求体 `nl2sqlOnly=true` | 计划走原 SQL 链路（Planner → `SqlGenerateNode`/`SemanticConsistencyNode`/`SqlExecuteNode`），金融节点未出现在计划与执行序列中 |

说明：SQL-only 场景中该演示数据源未配置语义模型，SQL 执行返回可解释错误，不影响“金融授权校验生效”的结论；能力关闭配置在 CLI/API 请求中不可由 LLM/客户端覆盖。

## 2. 用例 7：普通 SQL 分析回归

真实模型请求普通交易明细查询（不涉及金融指标）：

```text
IntentRecognitionNode -> EvidenceRecallNode -> QueryEnhanceNode -> SchemaRecallNode
  -> TableRelationNode -> FeasibilityAssessmentNode -> PlannerNode
  -> SqlGenerateNode -> SemanticConsistencyNode -> SqlExecuteNode -> ReportGeneratorNode
```

- 无 `FinancialMetricNode`、无金融授权错误、无 SSE error 事件；
- 报告仍经原 `ReportGeneratorNode` 输出（普通路径未受金融缓冲改造影响）；
- 与 S2/S4 基线行为一致。

## 3. 单元/集成回归（汇总）

- 全量 `mvn clean verify`：见 `S5-test-results.md`（POC 工程）。
- 金融相关新测试：`FinancialMetricServiceTest`（40）、`FinancialResultAdapterTest`（26）、`FinancialPOCPropertiesTest`（8）、`FinancialMetricNodeTest`（8）、`FinancialGraphIntegrationTest`（3）、`GraphResumeConcurrencyTest`（2）、`FinancialMixedPlanIntegrationTest`（4）、`FinancialCheckpointIntegrationTest`（4）、`GraphServiceImplTest`（27，其中 CR-02 新增 9）、`ReportFinancialRevalidationTest`（8）。
- 原有测试未删除、未跳过、未修改预期；JaCoCo 门禁未降低。
