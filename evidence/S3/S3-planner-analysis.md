---
title: "S3 Planner 协议与增量扩展"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 Planner 协议与增量扩展

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 调用与协议

VERIFIED：PlannerNode.apply 选完整/SQL-only分支，流完成后以 trim 后 JSON String 写 PLANNER_NODE_OUTPUT；PlanProcessUtil.getPlan 使用 BeanOutputConverter<Plan> 转为 DTO。Planner 不负责执行工具。com.alibaba.cloud.ai.dataagent.workflow.node.PlannerNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlannerNode.java:53](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlannerNode.java:53)（ apply(）；com.alibaba.cloud.ai.dataagent.util.PlanProcessUtil；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/PlanProcessUtil.java:101](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/PlanProcessUtil.java:101)（public static Plan getPlan）

| 层级 | 实际字段/类型 | 依据 |
| --- | --- | --- |
| Plan | thought_process:String；execution_plan:List<ExecutionStep> | com.alibaba.cloud.ai.dataagent.dto.planner.Plan；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/Plan.java:32](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/Plan.java:32)（class Plan） |
| ExecutionStep | step:int；tool_to_use:String；tool_parameters:ExecutionStep.ToolParameters | com.alibaba.cloud.ai.dataagent.dto.planner.ExecutionStep；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/ExecutionStep.java:28](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/ExecutionStep.java:28)（class ExecutionStep） |
| ToolParameters | instruction:String；summary_and_recommendations:String；sql_query:String。不是 Map，不支持任意 List/Map 参数 | com.alibaba.cloud.ai.dataagent.dto.planner.ExecutionStep；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/ExecutionStep.java:47](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/ExecutionStep.java:47)（class ToolParameters） |

工具 JSON 值是 SQL_GENERATE_NODE / PYTHON_GENERATE_NODE / REPORT_GENERATOR_NODE；它们不同于前端 nodeName 的 SqlGenerateNode 等 Java simpleName。现有 DTO toolToUse 只是 String，真正白名单在 Executor；Prompt 描述不是服务端强校验。com.alibaba.cloud.ai.dataagent.workflow.node.PlanExecutorNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlanExecutorNode.java:46](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlanExecutorNode.java:46)（SUPPORTED_NODES）

## Prompt 输入与校验边界

| 输入 | 来源 |
| --- | --- |
| user_question | canonical query；修复时包装 previous_plan/validation_feedback |
| schema | TABLE_RELATION_OUTPUT SchemaDTO → PromptHelper.buildMixMacSqlDbPrompt |
| evidence | EVIDENCE |
| semantic_model | GENEGRATED_SEMANTIC_MODEL_PROMPT（拼写为上游原样） |
| plan_validation_error | PLAN_VALIDATION_ERROR格式化 |
| format | BeanOutputConverter<Plan>.getFormat()生成 schema说明 |

源码：com.alibaba.cloud.ai.dataagent.workflow.node.PlannerNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlannerNode.java:70](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlannerNode.java:70)（private Flux<ChatResponse> handlePlanGenerate）；模板：[data-agent-management/src/main/resources/prompts/planner.txt:35](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/resources/prompts/planner.txt:35)（# 工具契约）。模板要求只读SQL、连续step、报告最后、不得编造数值；Executor 当前未完整强制连续step与报告最后，不能把模板要求描述成校验已实现。

JSON格式/工具参数错误由 Executor.buildValidationResult 增加 repairCount，dispatcher 决定再规划或结束。LLM连接/流错误与校验错误不同：可能直接到 GraphService.handleStreamError，并不会保证自动修复。BeanOutputConverter 对未知 JSON 字段的依赖默认行为本阶段没有运行验证，因此不能作为安全边界；S4 对金融计划使用原始JsonNode显式字段白名单。

SQL-only：com.alibaba.cloud.ai.dataagent.workflow.node.PlannerNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlannerNode.java:106](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlannerNode.java:106)（private Flux<ChatResponse> handleNl2SqlOnly） → com.alibaba.cloud.ai.dataagent.dto.planner.Plan；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/Plan.java:48](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/Plan.java:48)（nl2SqlPlan）；不应通过修改该快捷分支偷偷插入金融步骤。人工拒绝清空旧计划，写 validation_error、step=1、repair+1；下一轮使用反馈重新规划。批准则 review=false 返回 Executor。

[可编辑图：planner-classes](diagrams/planner-classes.mmd)

## S4 最小协议扩展（PROPOSED）

ToolParameters 增加可选 FinancialMetricRequest financial_metrics 字段（typed对象，内部 List<String> metric_codes），保留现有字符串字段。不要把整套 ToolParameters 改成 Object/Map。金融请求只允许 metrics、period、scope、currency、fixture_id；不接收金额、SQL、数据源凭证、tenant或任意文件路径。

Planner prompt 增加受服务端能力开关生成的 financial_tool_contract 区块，普通 Agent 填空并保持原工具集合；开启时加唯一 FinancialMetricNode 契约及“指定六指标必须走确定性工具、不能SQL/Python代算”优先规则。PlannerNode 与 Executor、FinancialMetricNode 三处使用相同服务端授权判断；只改prompt不够。

完整模式候选计划：

~~~json
{"thought_process":"使用已确认POC交易范围，由确定性工具计算后汇总。","execution_plan":[{"step":1,"tool_to_use":"FINANCIAL_METRIC_NODE","tool_parameters":{"financial_metrics":{"metric_codes":["M001","M002","M011","M012","M013","M028"],"period":"2026-01","scope":"GROSS","currency":"CNY","fixture_id":"POC-202601-v1"}}},{"step":2,"tool_to_use":"REPORT_GENERATOR_NODE","tool_parameters":{"summary_and_recommendations":"逐项引用计算结果和交易证据，不重新计算或编造金额。"}}]}
~~~

financial_metrics 内 List 支持必须由新增 DTO、schema 和运行校验共同提供；当前上游并没有该字段。未知指标/字段/重复step/非法scope在执行前拒绝，纳入有限修复；用户拒绝或重规划必须清理失配的旧金融结果。
