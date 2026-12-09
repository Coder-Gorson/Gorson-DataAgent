---
title: "S3 执行器、SQL 修复与终止"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 执行器、SQL 修复与终止

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 原执行器的真实推进机制

com.alibaba.cloud.ai.dataagent.workflow.node.PlanExecutorNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlanExecutorNode.java:50](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlanExecutorNode.java:50)（public Map<String, Object> apply）：每次进入都反序列化并校验整个计划。列表不能空；支持工具限定三项；SQL/Python要求instruction非空，Report要求summary非空。人工审核优先于当前步骤路由。PLAN_CURRENT_STEP缺省1，以 executionPlan.get(currentStep-1) 选择步骤，不按 step 字段搜索。

currentStep>size 时写 step=1，下一节点 SQL-only→END，其余→Report；这不等同验证了最后一步报告。如完整计划缺少显式Report，回退Report取到第1步summary可能null。候选金融计划强制末尾唯一Report，避免依赖这条宽松回退。

成功推进由具体执行节点负责，Executor不自行++。SQL在 executeAndStoreResult 写 step_N/step+1；Python在 PythonAnalyze 完成写 step_N_analysis/step+1。com.alibaba.cloud.ai.dataagent.workflow.node.SqlExecuteNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:175](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:175)（private ExecutedSqlResult executeAndStoreResult）；com.alibaba.cloud.ai.dataagent.workflow.node.PythonAnalyzeNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PythonAnalyzeNode.java:76](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PythonAnalyzeNode.java:76)（updatedSqlResult.put）

原 SQL 存储块 catch stateEx 后仍可能保留已推进索引，且 setSqlQuery 作用于临时反序列化 Plan，未见重写 PLANNER_NODE_OUTPUT，不能保证报告拿到sql_query。此为静态风险，不修改上游；金融节点必须先完整构造结果，再一次性返回map，失败不推进。

校验失败 repairCount+1；dispatcher >2结束，因此初始失败后最多再修复2轮，不是无限重试。批准人工审核 review=false；拒绝 repair+1，step重置1。错误流与业务END是两种终止：END可能只产生complete而不保证成功业务结果。com.alibaba.cloud.ai.dataagent.workflow.dispatcher.PlanExecutorDispatcher；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/dispatcher/PlanExecutorDispatcher.java:34](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/dispatcher/PlanExecutorDispatcher.java:34)（MAX_REPAIR_ATTEMPTS）；com.alibaba.cloud.ai.dataagent.workflow.node.HumanFeedbackNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/HumanFeedbackNode.java:45](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/HumanFeedbackNode.java:45)（if (repairCount >= 3)）

[可编辑图：executor-flow](diagrams/executor-flow.mmd)

[可编辑图：executor-classes](diagrams/executor-classes.mmd)

## SQL生成、校验与执行

| 阶段 | 方法、调用与结构 | 依据 |
| --- | --- | --- |
| 生成 | SqlGenerateNode.apply按当前步instruction；retryDto选择首次/修复；Flux收集后sqlTrim；计数和旧失败SQL比较 | com.alibaba.cloud.ai.dataagent.workflow.node.SqlGenerateNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlGenerateNode.java:69](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlGenerateNode.java:69)（public Map<String, Object> apply） |
| 提取 | Nl2SqlService.sqlTrim仅MarkdownParserUtil.extractRawText.trim，不是完整SQL解析/安全策略 | com.alibaba.cloud.ai.dataagent.service.nl2sql.Nl2SqlService；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/nl2sql/Nl2SqlService.java:37](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/nl2sql/Nl2SqlService.java:37)（default String sqlTrim） |
| 结构 | SemanticConsistency先调用SqlUtil.findGeneratedSqlValidationError：多语句或?占位拒绝；解析RuntimeException吞为Optional.empty，让后续路径处理 | com.alibaba.cloud.ai.dataagent.util.SqlUtil；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/SqlUtil.java:82](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/SqlUtil.java:82)（public static Optional<String> findGeneratedSqlValidationError） |
| 语义 | 构造SemanticConsistencyDTO(schema/evidence/userQuery/current instruction/dialect/sql)，模型判断，false写SqlRetryDto.semantic | com.alibaba.cloud.ai.dataagent.workflow.node.SemanticConsistencyNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SemanticConsistencyNode.java:64](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SemanticConsistencyNode.java:64)（public Map<String, Object> apply） |
| 选数据源 | AGENT_ID→DatabaseUtil.getAgentDbConfig/getAgentAccessor；不是取LLM自报datasource | com.alibaba.cloud.ai.dataagent.workflow.node.SqlExecuteNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:110](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:110)（getAgentDbConfig） |
| JDBC | Accessor.executeSqlAndReturnObject→SQL执行器/JDBC；池使用wall,stat（达梦例外），Druid墙可拒绝不合法SQL | com.alibaba.cloud.ai.dataagent.connector.pool.AbstractDBConnectionPool；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/connector/pool/AbstractDBConnectionPool.java:189](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/connector/pool/AbstractDBConnectionPool.java:189)（String filters =） |
| 封装 | ResultSetBO: column List<String>、data List<Map<String,String>>、errorMsg；执行结果JSON存step_N | com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/bo/schema/ResultSetBO.java:33](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/bo/schema/ResultSetBO.java:33)（class ResultSetBO） |
| 失败 | executeSqlQuery onErrorResume写SqlRetryDto.sqlExecute；SQLExecutorDispatcher回生成；不推进step | com.alibaba.cloud.ai.dataagent.workflow.node.SqlExecuteNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:154](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:154)（onErrorResume） |
| 停止 | 生成次数配置maxSqlRetryCount默认10；执行修复SQL归一化后与失败SQL相同会END；不保证所有错误被重试 | com.alibaba.cloud.ai.dataagent.properties.DataAgentProperties；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/properties/DataAgentProperties.java:43](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/properties/DataAgentProperties.java:43)（maxSqlRetryCount） |

## S2 445事件的故障解释

OBSERVED：首次SQL流包含模型示例/SCHEMA等正文；Semantic校验通过后，SQL执行被Druid拒绝。上游sqlTrim只移除Markdown外壳；结构guard在Druid解析异常时放行至既有语义/执行路径，而语义LLM判断不保证SQL语法正确。执行异常写入SqlRetryDto，下一次SqlGenerate使用失败SQL+错误原因调用修复模板，第二次有效查询返回收入1500000、支出400000，原链自动恢复。证据 ../S2/ui-GQvKVw/sse.json（不得把页面上模型错误说明的订单日期当作真实计划需求）。这说明本次恢复成功，不证明所有SQL都可靠或只读安全已经完备。

本阶段没有修复SQL提取，也没有重跑模型请求。SQL/Python回归需保留原链，金融结果不走LLM计算，也不绕过现有datasource授权。

## 新金融节点接回条件（PROPOSED）

Executor白名单和金融参数校验→PLAN_NEXT_NODE=FINANCIAL_METRIC_NODE→Graph条件map包含该键→FinancialMetricNode→固定回边PLAN_EXECUTOR_NODE。成功done同批写完整step_N结果与currentStep+1；不能只返回SSE也不能指望Executor推进。失败抛明确异常到原错误链，默认不自动重试。只读确定性重放使用planHash+scopeHash+数据内容hash；若已完成且指纹一致复用结果、不再次累计；不同计划不得沿用旧结果。状态写入前崩溃允许重复纯计算，不承诺exactly-once数据库副作用。
