---
title: "S3 报告、SSE、前端与 Checkpoint"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 报告、SSE、前端与 Checkpoint

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 报告输入与调用链

com.alibaba.cloud.ai.dataagent.workflow.node.ReportGeneratorNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/ReportGeneratorNode.java:73](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/ReportGeneratorNode.java:73)（public Map<String, Object> apply） 读取Plan JSON、canonical query、当前步骤、Agent和HashMap<String,String>执行历史。buildAnalysisStepsAndData按列表位置读取step_N和step_N_analysis，不依赖工具名才聚合；SQL字段只有非空才打印。generateReport经UserPromptService优化配置、PromptHelper构造Prompt，原LlmService.callUser生成。完成写RESULT并清空结果Map/当前步/计划；失败不进入成功done。

报告模板输入：userRequirementsAndPlan、analysisStepsAndData、summaryAndRecommendations；见 com.alibaba.cloud.ai.dataagent.prompt.PromptHelper；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/prompt/PromptHelper.java:150](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/prompt/PromptHelper.java:150)（buildReportGeneratorPromptWithOptimization） 与 [data-agent-management/src/main/resources/prompts/report-generator-plain.txt:1](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/resources/prompts/report-generator-plain.txt:1)。数据是Prompt上下文，不能把它等同于金额强约束。

| 方案 | 兼容性与代价 | 结论 |
| --- | --- | --- |
| A 原map直接塞任意金融JSON | Report可拼接；SqlResultSetExtractor却按ResultSetBO解释，Python可能忽略/误读；缺少统一证据协议 | 可试验，不首选 |
| B 金融结果适配器 | 金融DTO转ResultSetBO-compatible JSON，存step_N；SSE可用原ResultBO；报告做限定的金融证据校验/引用适配 | 首选；保留原报告生成调用与聚合主流程 |
| C 新ReportContext/State | 影响节点读写、serializer、报告及回归，POC没有必要 | 仅B无法表达复杂版本关系时提交评审 |

## Node→浏览器→持久化

com.alibaba.cloud.ai.dataagent.util.FluxUtil；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/FluxUtil.java:136](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/FluxUtil.java:136)（private static Flux<GraphResponse<StreamingOutput>> toStreamingResponseFlux） 将ChatResponse包装StreamingOutput(nodeClass.simpleName)，最后GraphResponse.done(stateDelta)，异常GraphResponse.error。com.alibaba.cloud.ai.dataagent.service.graph.GraphServiceImpl；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:381](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:381)（private void handleStreamNodeOutput） 转为GraphNodeResponse，按TextType标记切换内容类型、过滤标记、分配stepId/attempt。普通非streaming NodeOutput不自动形成节点SSE。

| 字段/事件 | 行为 | 依据 |
| --- | --- | --- |
| GraphNodeResponse | agentId/threadId/nodeName/text/textType/eventType/stepId/attempt/error/complete；业务nodeName是Java类simpleName | com.alibaba.cloud.ai.dataagent.vo.GraphNodeResponse；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/vo/GraphNodeResponse.java:29](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/vo/GraphNodeResponse.java:29)（class GraphNodeResponse） |
| GraphEventType | NODE_OUTPUT、FINAL_ANSWER、HUMAN_FEEDBACK_REQUIRED | com.alibaba.cloud.ai.dataagent.enums.GraphEventType；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/enums/GraphEventType.java:18](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/enums/GraphEventType.java:18)（enum GraphEventType） |
| TextType | JSON/PYTHON/SQL/MARK_DOWN/RESULT_SET/TEXT；开始/结束标记由GraphService识别 | com.alibaba.cloud.ai.dataagent.enums.TextType；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/enums/TextType.java:23](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/enums/TextType.java:23)（enum TextType） |
| RESULT_SET | JSON是ResultBO（resultSet+displayStyle），不是只发List；SQL可先表格后图表更新 | com.alibaba.cloud.ai.dataagent.workflow.node.SqlExecuteNode；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:220](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/workflow/node/SqlExecuteNode.java:220)（private Flux<ChatResponse> resultPayloadResponses） |
| complete/error | SSE命名事件；complete还可能表示等待人工输入，不是整业务成功标志 | com.alibaba.cloud.ai.dataagent.service.graph.GraphServiceImpl；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:314](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:314)（private void handleStreamComplete） |
| 浏览器解析 | EventSource.onmessage JSON.parse，监听命名complete/error；网络错误另分支 | [data-agent-frontend-nuxt/app/services/graph/index.ts:132](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-frontend-nuxt/app/services/graph/index.ts:132)（new EventSource） |
| 展示 | 按stepId/attempt聚合timeline；未知节点有fallback；ReportGeneratorNode专门处理MARK_DOWN | [data-agent-frontend-nuxt/app/stores/chat.ts:428](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-frontend-nuxt/app/stores/chat.ts:428)（response.nodeName ===） |
| 表/报告组件 | ChatWorkflowTimeline消费RESULT_SET，ChatMessageList抽取report，ChatStreamingReport流式Markdown | [data-agent-frontend-nuxt/app/components/chat/ChatWorkflowTimeline.vue:103](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-frontend-nuxt/app/components/chat/ChatWorkflowTimeline.vue:103)（RESULT_SET） |

持久化不是ReportNode直接插入fin_report：前端完成回调将nodeBlocks序列化为messageType=timeline，通过chatService.saveMessage→ChatController→ChatMessageServiceImpl→ChatMessageMapper→chat_message。报告内容包含在timeline中，刷新时组件解析；FINAL_ANSWER另存text。网络断开/前端保存失败意味着“已经流式展示”不保证历史已落库。[data-agent-frontend-nuxt/app/stores/chat.ts:493](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-frontend-nuxt/app/stores/chat.ts:493)（const timelineMsg）；com.alibaba.cloud.ai.dataagent.service.chat.ChatMessageServiceImpl；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/chat/ChatMessageServiceImpl.java:32](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/chat/ChatMessageServiceImpl.java:32)（class ChatMessageServiceImpl）；com.alibaba.cloud.ai.dataagent.controller.ChatController；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/controller/ChatController.java:48](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/controller/ChatController.java:48)（class ChatController）

[可编辑图：sse-report-sequence](diagrams/sse-report-sequence.mmd)

PROPOSED：金融SSE复用RESULT_SET与TEXT，前端0必改文件；显示中文名称/图标属于可选UX，不计最小清单。仍需S4实测未知nodeName表格展示、历史报告恢复、错误与complete。新页面0。

## Checkpoint 依赖证据

应用接线：com.alibaba.cloud.ai.dataagent.config.DataAgentConfiguration；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/config/DataAgentConfiguration.java:305](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/config/DataAgentConfiguration.java:305)（public BaseCheckpointSaver mysqlCheckpointSaver） 使用同一Graph serializer、管理DataSource、CREATE_IF_NOT_EXISTS；条件属性type=mysql（缺省）或memory。不存在应用schema.sql里自行定义的checkpoint表。编译interruptBefore(HUMAN_FEEDBACK_NODE)。

本地graph-core 1.1.2.2未附源码jar；因此依赖内部结论用 javap 字节码方法和证据行，不伪造Java源码行号：[mysql-saver-bytecode.txt](mysql-saver-bytecode.txt)、[checkpoint-bytecode.txt](checkpoint-bytecode.txt)。类 com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.MysqlSaver（initTables/encodeState/decodeState/loadedCheckpoints/release），com.alibaba.cloud.ai.graph.StateGraph（构造/static initializer），com.alibaba.cloud.ai.graph.checkpoint.Checkpoint。

字节码定位（是证据文本行，不是Java源码行）：MysqlSaver.encodeState 124、decodeState 145、loadedCheckpoints 157、release的UPDATE 477、initTables 799、GRAPH_THREAD DDL 830、GRAPH_CHECKPOINT DDL 834、唯一索引 IDX_GRAPH_THREAD_NAME_RELEASED(thread_name,is_released) 838。方法名+类全名可在证据中检索。CREATE_IF_NOT_EXISTS后仍尝试创建索引并仅忽略MySQL 1061重复索引错误，所以“表已存在”不必然免除相关初始化权限。

| 表/对象 | 核对结构与行为 |
| --- | --- |
| GRAPH_THREAD | thread_id VARCHAR(36) PK；thread_name VARCHAR(255)；is_released BOOLEAN NOT NULL DEFAULT FALSE；线程名关联RunnableConfig.threadId |
| GRAPH_CHECKPOINT | checkpoint_id VARCHAR(36) PK；thread_id FK；node_id/next_node_id VARCHAR(255)；state_data JSON；saved_at TIMESTAMP。GRAPH_FK_THREAD引用GRAPH_THREAD并ON DELETE CASCADE |
| Checkpoint对象 | id、state Map<String,Object>、nodeId、nextNodeId |
| 序列化 | StateGraph默认SpringAIJacksonStateSerializer；MysqlSaver encodeState调用dataToBytes再Base64存{binaryPayload:...}，decode逆过程；不是直接把Java对象作为普通JSON列解析 |
| 加载/释放 | 按thread_name、未release查询checkpoint，saved_at降序；release标记GRAPH_THREAD.is_released=true。不能把Checkpoint当永久财务审计台账 |
| 初始化 | MysqlSaver构造即initTables；CREATE_IF_NOT_EXISTS需要管理库建表/索引/引用权限，与业务查询账号权限不同；S2权限故障发生在此层 |

S2建表权限修正与可启动是OBSERVED，S3未执行DDL也没有核对当前在线数据库行。上游FK继续保留，ADR-09只约束自研金融表，不能据此删除checkpoint外键。

## 暂停、恢复和重复执行

GraphService正常complete先查checkpoint的nextNode是否HUMAN_FEEDBACK_NODE；待审核保留checkpoint，发HUMAN_FEEDBACK_REQUIRED再complete。恢复从请求构造feedback/feedback_content，updateState并加HUMAN_FEEDBACK_METADATA_KEY后stream(null,updatedConfig)。com.alibaba.cloud.ai.dataagent.service.graph.GraphServiceImpl；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:229](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:229)（RunnableConfig baseConfig）；com.alibaba.cloud.ai.dataagent.service.graph.GraphServiceImpl；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:442](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:442)（private boolean isAwaitingHumanFeedback）

HumanFeedbackNode空反馈→WAIT_FOR_FEEDBACK→自环；批准→review=false→Executor；拒绝→Planner、step=1、repair+1；>=3写字面量END。Graph.END在依赖为__END__，而HumanFeedbackDispatcher未转换字面END，静态上存在超限路由不匹配风险；S3不修复，不宣称上游超限分支PASS。

持久化state不自动保证进程重启后完整会话恢复：StreamContext在内存，multiTurn context还有独立存储生命周期，客户端必须持有正确thread/conversation/agent。S4应测试重建context、批准/拒绝、停止、断流、跨进程恢复；未执行前全部UNKNOWN。金融节点不改变暂停点、不建立第二saver，只存String/Map/List安全结构，重放纯计算；金融状态round-trip与金额String不丢精度必须测试。
