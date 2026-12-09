---
title: "S3 候选改动清单与边界"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 候选改动清单与边界

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 统计

全部PROPOSED，当前未创建任何金融Java实现。候选新增14文件＝6生产Java+6测试Java+2测试fixture；修改11文件＝6既有生产Java+1Planner模板+4既有测试Java。总25候选路径。必要上游生产核心改动为6个Java类，不能以行数或比例虚构复用率。若评审改变报告校验策略或修复上游缺陷，重新计数。

| 拟新增路径（相对基线根） | 目的/类方法与字段 |
| --- | --- |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/FinancialMetricNode.java | NodeAction.apply；二次校验服务端能力/范围，调用服务和适配器，复用FluxUtil；完成回写结果并推进step |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/financial/FinancialMetricService.java | 纯calculate(List<Transaction>,request)与只读loadPocTransactions(agentId)；Transaction作为嵌套record；BigDecimal六指标，禁止LLM与expected.json |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/financial/FinancialMetricRequest.java | metric_codes List<String>、period、scope、currency、fixture_id；严格字段及值约束 |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/financial/FinancialMetricResult.java | schemaVersion、planHash、inputHash、范围、六指标Decimal/证据；MetricResult嵌套类型 |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/FinancialResultAdapter.java | toStepResultJson/toResultBO/buildEvidenceSection/validateReportReferences；保持ResultSetBO的column/data外壳 |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/properties/FinancialPocProperties.java | @Component/@ConfigurationProperties；enabled默认false、allowedAgentIds、fixtureId；可信服务端配置，禁止从Prompt授权 |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/service/financial/FinancialMetricServiceTest.java | 六指标、变异输入、范围/金额/证据测试 |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/workflow/node/FinancialMetricNodeTest.java | done更新、失败不推进、重复执行、关闭开关、非法Agent |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/util/FinancialResultAdapterTest.java | 结果协议、金额字符串、报告引用错误、JSON转义与Python抽取兼容 |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/workflow/FinancialGraphIntegrationTest.java | 原Graph受控模型计划、SQL+金融+Report、原SSE、不依赖真实LLM |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/workflow/FinancialCheckpointIntegrationTest.java | 现有MysqlSaver/serializer round-trip、审批/重放、取消、精度；只用隔离测试环境 |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/workflow/FinancialRealModelAcceptanceIT.java | 显式启用才运行；真实Planner产生金融步骤与报告引用证据，不将其默认纳入离线单测 |
| data-agent-management/src/test/resources/financial/transactions.csv | 复制原fixtures并核验SHA256，仅测试资源 |
| data-agent-management/src/test/resources/financial/expected.json | 复制原expected，仅测试断言，生产代码禁止访问 |

| 拟修改既有路径（相对基线根） | 方法/字段与目的 |
| --- | --- |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/constant/Constant.java | 新增FINANCIAL_METRIC_NODE节点常量；不加State Key |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/config/DataAgentConfiguration.java | nl2sqlGraph注册Node；Executor条件map加金融目标；金融→Executor普通边；不新建Graph/saver |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/dto/planner/ExecutionStep.java | ToolParameters增加可选FinancialMetricRequest financialMetrics；保留现有字段及语义，兼容旧构造方式 |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlannerNode.java | handlePlanGenerate按trusted Agent capability注入金融契约；SQL-only保持原计划；修复不泄漏金融能力给普通Agent |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlanExecutorNode.java | SUPPORTED_NODES/validateExecutionStep与apply增加金融专属能力、原始字段白名单、范围、连续step、末尾Report校验；重规划时清理不匹配旧结果 |
| data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/ReportGeneratorNode.java | 仅金融计划增加Adapter引用校验与确定性证据节；保留generateReport及原Prompt构造/LLM调用/输出事件；普通计划原路径 |
| data-agent-management/src/main/resources/prompts/planner.txt | 新增受控financial_tool_contract占位与优先级规则；关闭时不暴露新工具；不是另建Planner |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/workflow/node/orchestration/PlannerNodeTest.java | 关闭/开启契约、schema、SQL-only与修复Prompt兼容 |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/workflow/node/PlanExecutorNodeTest.java | 工具路由、非法字段/范围、索引/末步/关闭能力拒绝 |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/workflow/node/ReportGeneratorNodeTest.java | 金融金额引用/证据确定性、无金融时旧路径、不伪成功 |
| data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/config/DataAgentConfigurationTest.java | 17节点39展开边、路由可编译、原16节点完整保留 |

## 不需要修改的契约

PROPOSED：PlanExecutorDispatcher本来返回PLAN_NEXT_NODE，新增合法Graph map即可；不新增Dispatcher。Plan/PlanProcessUtil主流程、GraphService、FluxUtil、CheckpointSaver、NL2SQL/Python主链、Report模板、前端、POM、数据库脚本0必改；ExecutionStep嵌套DTO增字段可能影响@AllArgsConstructor调用，S4必须检查现有构造使用并提供兼容构造，不能让清单外调用方被动损坏。

新Properties使用新前缀和服务器环境配置，默认false；不开新页面/动态配置表。普通Agent/schema不暴露金融字段的严格程度应由S4 schema测试确认：即使DTO全局schema包含可选字段，也必须通过受控工具契约和Executor拒绝未授权调用，若要求schema完全隐藏则需要局部schema裁剪并更新PlannerNode测试。

所有既有修改路径在本地固定基线已核对存在；新路径必须在S4执行前再次确认未被并行工作占用。本阶段只写evidence/S3；正式staged文档及docs/参考资料哈希由verify脚本比对。

## 预期检查顺序

S4获批后：先pure service单测→DTO/校验/受控Prompt→注册节点与回边→结果Adapter/SSE→报告引用保护→原Graph受控集成→checkpoint恢复→普通Agent回归→真实模型/浏览器。每一步失败保留失败证据；不依靠跳过测试/伪造模型文本通过POC-03至后续门禁。
