---
title: "S4 Graph 集成与拓扑核验"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 Graph 集成与拓扑核验

## 1. 实测结论

VERIFIED（`FinancialGraphIntegrationTest#graphTopologyRegistersTheFinancialNodeAndKeepsTheExpectedAmounts`，非引用预期值）：

| 项目 | 实测值 | 核验方法 |
| --- | --- | --- |
| 业务节点数 | **17** | 生产 `DataAgentConfiguration.nl2sqlGraph(...)` 生成 PLANTUML 后，统计 `usecase "` 出现次数 = 17；并逐一断言 `WORK_NODE_IDS` 全部存在 |
| 普通边（工作节点间） | 6 | 遍历 `CompiledGraph.getEdge(nodeId)`，`edge.id() != null` 计数 |
| 展开条件边 | 32 | 遍历 `edge.value().mappings().size()` 求和 |
| START 出边 | 1 | `getEdge(StateGraph.START)` 非空 |
| 展开边合计 | **39** | 6 + 32 + 1 = 39 |
| 金融节点回边 | `FINANCIAL_METRIC_NODE → PLAN_EXECUTOR_NODE` | `getEdge(FINANCIAL_METRIC_NODE).id()` == `PLAN_EXECUTOR_NODE` |
| Executor 条件映射 | 7 条，含 `FINANCIAL_METRIC_NODE → FINANCIAL_METRIC_NODE` | `getEdge(PLAN_EXECUTOR_NODE).value().mappings()` |
| 信封 State Key | 包含 `FINANCIAL_METRIC_NODE_OUTPUT` | `CompiledGraph.getKeyStrategyMap()` |

S3 候选预期为 17 节点 / 39 边，实测一致；普通 SQL、Python、Report 节点与边未调整。

## 2. 17 个业务节点

`INTENT_RECOGNITION_NODE`、`EVIDENCE_RECALL_NODE`、`QUERY_ENHANCE_NODE`、`SCHEMA_RECALL_NODE`、`TABLE_RELATION_NODE`、`FEASIBILITY_ASSESSMENT_NODE`、`PLANNER_NODE`、`PLAN_EXECUTOR_NODE`、`SQL_GENERATE_NODE`、`SQL_EXECUTE_NODE`、`SEMANTIC_CONSISTENCY_NODE`、`PYTHON_GENERATE_NODE`、`PYTHON_EXECUTE_NODE`、`PYTHON_ANALYZE_NODE`、`HUMAN_FEEDBACK_NODE`、`REPORT_GENERATOR_NODE`、`FINANCIAL_METRIC_NODE`（新增）。

## 3. 拓扑（变更后，Mermaid）

```mermaid
flowchart TD
    START([START]) --> INTENT[INTENT_RECOGNITION_NODE]
    INTENT -->|conditional| EVID[EVIDENCE_RECALL_NODE]
    INTENT -->|conditional| END1([END])
    EVID --> QE[QUERY_ENHANCE_NODE]
    QE -->|conditional| SCHEMA[SCHEMA_RECALL_NODE]
    QE -->|conditional| END1
    SCHEMA -->|conditional| TR[TABLE_RELATION_NODE]
    SCHEMA -->|conditional| END1
    TR -->|conditional| FEAS[FEASIBILITY_ASSESSMENT_NODE]
    TR -->|retry| TR
    TR -->|conditional| END1
    FEAS -->|conditional| PLANNER[PLANNER_NODE]
    FEAS -->|conditional| END1
    PLANNER --> PE[PLAN_EXECUTOR_NODE]
    PE -->|validation failed| PLANNER
    PE -->|next=SQL| SQLG[SQL_GENERATE_NODE]
    PE -->|next=PYTHON| PYG[PYTHON_GENERATE_NODE]
    PE -->|next=FINANCIAL| FIN[FINANCIAL_METRIC_NODE 新增]
    PE -->|next=REPORT| REPORT[REPORT_GENERATOR_NODE]
    PE -->|human review| HF[HUMAN_FEEDBACK_NODE]
    PE -->|max repair| END1
    SQLG -->|conditional| SQLG
    SQLG -->|conditional| SEM[SEMANTIC_CONSISTENCY_NODE]
    SQLG -->|conditional| END1
    SEM -->|conditional| SQLG
    SEM -->|conditional| SQLE[SQL_EXECUTE_NODE]
    SQLE -->|conditional| SQLG
    SQLE -->|conditional| PE
    PYG --> PYE[PYTHON_EXECUTE_NODE]
    PYE -->|conditional| PYA[PYTHON_ANALYZE_NODE]
    PYE -->|conditional| PYG
    PYE -->|conditional| END1
    PYA --> PE
    FIN --> PE
    HF -->|reject| PLANNER
    HF -->|approve| PE
    HF -->|wait feedback| HF
    HF -->|max repair| END1
    REPORT --> END1
```

节点常量与 Graph 注册位于 `DataAgentConfiguration.java`；金融节点注册在 `addNode(FINANCIAL_METRIC_NODE, ...)`，回边为 `addEdge(FINANCIAL_METRIC_NODE, PLAN_EXECUTOR_NODE)`，Executor 条件映射新增 `FINANCIAL_METRIC_NODE, FINANCIAL_METRIC_NODE`。

## 4. 受控集成测试场景（3 项，VERIFIED）

测试装配方式：使用**生产** `DataAgentConfiguration` 装配图、生产 `CompileConfig`（MemorySaver，人工审核中断点未关闭），复用真实 `PlannerNode`、`PlanExecutorNode`、`FinancialMetricNode`、`ReportGeneratorNode`；仅替换外部设施：LLM 使用确定性 `MockLlmService`，数据库访问返回受控 fixture，其余业务节点用轻量 stub 保持原图拓扑。**不是**真实模型端到端。

1. `graphTopologyRegistersTheFinancialNodeAndKeepsTheExpectedAmounts`：拓扑与 State Key 断言（见 §1）。
2. `financialPlanRunsThroughTheOriginalGraphAndProducesAVerifiedReport`：
   - Planner 输出计划：step1 `FINANCIAL_METRIC_NODE`（`financial_metrics` = M011/M012/M013，period 2026-01，scope GROSS，currency CNY，fixture POC-202601-v1），step2 `REPORT_GENERATOR_NODE`；
   - 执行轨迹包含 `PLANNER_NODE → PLAN_EXECUTOR_NODE → FINANCIAL_METRIC_NODE → PLAN_EXECUTOR_NODE → REPORT_GENERATOR_NODE → END`；
   - 未出现 `SQL_GENERATE_NODE`/`SQL_EXECUTE_NODE`；
   - 最终 State 中 `result` 包含已验证金额 `1000000.00`/`400000.00`/`600000.00` 与确定性指标表标题；
   - 最终报告不含未替换的 `{{metric:` 引用；Flux 信封 key 不残留于 State。
3. `financialPlanIsRejectedWhenTheCapabilityIsDisabled`：能力关闭时同计划被 Executor 拒绝，State 中 `PLAN_VALIDATION_ERROR` 含 "Financial capability is not enabled for this Agent"，金融节点从未执行。

## 5. 状态回写（复用 step_N）

金融节点成功时同批写入：

```json
{
  "SQL_EXECUTE_NODE_OUTPUT": {"step_1": "{ResultSetBO 兼容 JSON}", ...原有其他 step 保留...},
  "PLAN_CURRENT_STEP": 2,
  "FINANCIAL_METRIC_NODE_OUTPUT": "<Flux 信封，仅流式输出期使用>"
}
```

- step JSON 顶层与 `ResultSetBO` 一致：`column`、`data`（`List<Map<String,String>>`，单元格全为字符串）、`errorMsg`；列与值见 [S4-implementation.md](S4-implementation.md) §5。
- 写入采用“复制现有 Map 后修改”，`PlanExecutorNode` 读到的其他 step（如 SQL `step_N`）不被覆盖。
- 读取路径沿用 `ReportGeneratorNode` 原有 `SQL_EXECUTE_NODE_OUTPUT` + `step_N` 聚合逻辑，因此 Report 不需要为新节点新增数据通道。
- 失败不写 step、不推进 `PLAN_CURRENT_STEP`。

## 6. SSE 兼容性

- 金融节点结果事件：`FluxUtil.createStreamingGeneratorWithMessages` + `TextType.RESULT_SET` 的 start/正文/end 三段 + `ResultBO`（`resultSet` + `displayStyle{type:"table"}`）+ `GraphResponse.done(结果 Map)`，nodeName 为节点 simpleName，与 SQL 节点同一 SSE 形状。
- 金融报告事件：沿用 `TextType.MARK_DOWN` 三段 + `GraphResponse.done`；不同在于内容在 Java 侧完整校验/渲染后才流式发出（缓冲导致首字延迟，已接受）。
- 受控集成测试断言了事件序列与 done 映射；**真实浏览器 SSE 渲染未在 S4 重验**（S5 范围，S2 有历史证据）。
