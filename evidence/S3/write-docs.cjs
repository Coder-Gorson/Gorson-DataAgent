// Documentation generator; reads the fixed source and writes only S3 evidence.
const fs=require('fs'),path=require('path');
const root=process.cwd(),out=path.join(root,'evidence/S3'),src=path.join(root,'target/s2-27e7baa/source');
const index=JSON.parse(fs.readFileSync(path.join(out,'source-index.json'),'utf8'));
const graph=JSON.parse(fs.readFileSync(path.join(out,'graph-inventory.json'),'utf8'));
const usage=JSON.parse(fs.readFileSync(path.join(out,'state-usage.json'),'utf8'));
const baseline=JSON.parse(fs.readFileSync(path.join(out,'baseline-verification.json'),'utf8'));
const sha=baseline.sha, anchors=[];
function file(s){const exact=index.find(x=>x.path===s);if(exact)return exact;const a=index.filter(x=>x.path.endsWith('/'+s));if(a.length!==1)throw Error('ambiguous/missing '+s);return a[0];}
function ref(s,needle){let f=file(s),ls=fs.readFileSync(path.join(src,f.path),'utf8').split(/\r?\n/),n=needle?ls.findIndex(l=>l.includes(needle))+1:1;if(!n)throw Error(s+' missing '+needle);anchors.push({file:f.path,line:n,needle:needle||''});return (f.class?f.class+'；':'')+'['+f.path+':'+n+']('+path.join(src,f.path).replaceAll('\\','/')+':'+n+')'+(needle?'（'+needle+'）':'');}
function doc(name,title,parts){fs.writeFileSync(path.join(out,name),'---\ntitle: "'+title+'"\nstage: S3\nbaseline_sha: "'+sha+'"\ndate: "2026-12-07"\nstatus: review-ready\n---\n\n# '+title+'\n\n'+parts.join('\n\n')+'\n');}
function table(headers,rows){return '| '+headers.join(' | ')+' |\n| '+headers.map(()=>'---').join(' | ')+' |\n'+rows.map(r=>'| '+r.map(x=>String(x).replaceAll('|','\\|').replaceAll('\n',' ')).join(' | ')+' |').join('\n');}
function diagram(name,text){fs.writeFileSync(path.join(out,'diagrams',name+'.mmd'),text+'\n');return '[可编辑图：'+name+'](diagrams/'+name+'.mmd)';}
function enclosingMethod(p,line){const lines=fs.readFileSync(path.join(src,p),'utf8').split(/\r?\n/);for(let i=line-1;i>=0;i--){const m=lines[i].match(/^\s*(?:public|protected|private)\s+(?:static\s+)?(?:final\s+)?[\w<>,? .\[\]]+\s+(\w+)\s*\(/);if(m&&!lines[i].includes('='))return m[1]+'（声明行'+(i+1)+'）';}return '字段/静态初始化';}
const status='状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。';
doc('S3-source-analysis.md','S3 源码范围、模块与装配',[
status,
'## 基线与保护',
'VERIFIED：分析 target/s2-27e7baa/source（无独立 .git，因此不能称其“Git 工作区干净”）。以正式仓库 git ls-tree 的固定 SHA 逐文件校验 735 个 tracked blob：23 完全一致、712 仅 CRLF、0 内容差异。正式工程 HEAD='+baseline.rootHead+'，分支 '+baseline.branch+'；正式工程并非直接处于上游 SHA。17 个既有 staged 文档保留，tracked unstaged diff 为空；未跟踪参考资料另存 SHA-256。证据：[baseline-verification.json](baseline-verification.json)。',
'OBSERVED：S2 原生 WSL Git 副本的 SHA/clean 记录及 LF verify 结果见 ../S2/linux-git-head.txt、linux-lf-status.txt、linux-lf.exit 和 S2-baseline.md。本阶段未把历史 clean 声明为当前 WSL 临时目录仍在；当前分析对象经过全部 blob 校验，不重新克隆 main。基线文件可复现，但 target 可能被将来 clean 删除，应在技术评审前保留该副本。',
'## 实际工程与依赖',
table(['对象','实际结构/版本','依据'],[
['父工程','spring-ai-alibaba-data-agent；packaging pom；只声明 data-agent-management 一个 Maven 子模块',ref('pom.xml','<modules>')],
['后端','spring-ai-alibaba-data-agent-management；Spring Boot 应用，非独立 graph Maven 模块',ref('data-agent-management/pom.xml','<artifactId>spring-ai-alibaba-data-agent-management')],
['版本','Java target 17；Spring Boot 3.4.8；Spring AI 1.1.2；Alibaba Graph/Sandbox 1.1.2.2；MyBatis starter 3.0.4；Druid 1.2.22',ref('pom.xml','<spring-ai-alibaba.version>')],
['向量','Elasticsearch client 8.18.0；这不是 ES 7.17.20 已兼容的证明。S3 不接入或升级 ES',ref('pom.xml','<elasticsearch-client.version>')],
['前端','data-agent-frontend-nuxt 独立 Nuxt/Vue 包，不在 Maven reactor；Nuxt ^4.3.0、Vue ^3.5.27、TS ^5.9.3、Vitest ^3.2.7，均为声明范围而非安装实测版本',ref('data-agent-frontend-nuxt/package.json','"dependencies"')],
['其他','根 mvnw/mvnw.cmd/.mvn；README.md；docs/QUICK_START.md；前端 pnpm-lock.yaml；resources/sql/schema.sql；resources/application.yml。未复制配置值以免泄密。','固定 tree 全量清单见 baseline-verification 与 source-index']
]),
diagram('maven-modules','flowchart TD\n Parent["root pom / dependencyManagement"] --> Management["data-agent-management"]\n Management --> Graph["external graph-core 1.1.2.2"]\n Management --> Sandbox["external sandbox 1.1.2.2"]\n Management --> SpringAI["Spring AI 1.1.2"]\n Management --> JDBC["MyBatis / JDBC / Druid"]\n UI["Nuxt frontend / pnpm"] -->|HTTP and SSE| Management'),
'## Java 包与 Bean 装配',
table(['包（统一前缀 com.alibaba.cloud.ai.dataagent）','责任与方向'],[
['controller','HTTP 输入、Graph 流、会话消息管理 → service；不是业务 Runtime 实现'],
['service.graph / service.llm / service.nl2sql','Graph 编译调用、模型请求、SQL prompt/生成；调用 workflow、connector、mapper 等'],
['workflow.node / workflow.dispatcher','NodeAction 返回 State 增量或 streaming generator；EdgeAction 返回路由字符串'],
['config / properties / util','Bean 与条件配置、属性、NodeBeanUtil/FluxUtil/StateUtil；NodeBeanUtil 从 ApplicationContext 取节点并包装 async'],
['mapper / entity','MyBatis 管理库持久化；没有应当虚构的 Spring Data Repository 层'],
['connector','Accessor/JDBC/pool/ddl 多数据源访问，与应用管理库 Datasource 的责任不同'],
['dto / bo / vo / constant / prompt','计划、schema/result、HTTP/SSE、状态常量与模板；金融 DTO 应跟随既有分层']
]),
'装配证据：'+ref('DataAgentApplication.java','class DataAgentApplication')+'；'+ref('NodeBeanUtil.java','getNodeBeanAsync')+'；'+ref('DataAgentConfiguration.java','public StateGraph nl2sqlGraph')+'。节点由 @Component 注册，Graph Bean 集中注册动作；GraphServiceImpl 构造时 compile 一次。'+ref('GraphServiceImpl.java','this.compiledGraph ='),
diagram('java-packages','flowchart LR\n Controller --> Service\n Service --> Mapper\n Mapper --> ManagementDB\n Service --> GraphRuntime\n GraphRuntime --> Nodes\n Nodes --> LlmService\n Nodes --> Connector\n Connector --> BusinessDB\n Nodes --> PromptDTO\n Config --> GraphRuntime\n Config --> Nodes\n Frontend --> Controller'),
'## 分析范围与复现',
'对 735 个基线文件做身份校验；对其中非 test 的 Java/XML/Vue/TS/SQL/TXT/JSON 建立 '+index.length+' 项文件索引。核心全文精读覆盖 Graph 配置、16 Nodes、11 Dispatchers、Planner DTO、GraphService、FluxUtil、SQL/Python/Report、前端 graph service/store/timeline/message、管理库 schema 与候选 51 表。source-index 是扫描范围，不表示每个文件每个方法均被人工审计；核心结论以 source-anchors 定位为准。',
'本阶段不运行应用、不调模型、不执行 SQL、不重跑 S2 测试。S2 verify PASS 为历史 OBSERVED；S3 验证只验证证据、引用和未改动约束。',
]);

const desc={
IntentRecognitionNode:'读取问题/多轮上下文 → 意图 DTO，闲聊可给 FINAL_ANSWER',
EvidenceRecallNode:'检索 Agent 知识并构造 EVIDENCE，失败路径可用空/无证据继续',
QueryEnhanceNode:'问题规范化/扩展、语义信息 → QueryEnhanceOutputDTO',
SchemaRecallNode:'向量/元数据召回 → 表与列 Document 列表',
TableRelationNode:'依据召回及 Agent datasource 构造 SchemaDTO、方言、重试错误',
FeasibilityAssessmentNode:'数据分析可行性 DTO，非分析直接结束',
PlannerNode:'完整模式调用 Planner LLM；SQL-only 构造单 SQL 计划',
PlanExecutorNode:'反序列化、全计划校验、人工审核、按列表索引路由',
SqlGenerateNode:'按当前步 instruction 生成/修复 SQL，流完成更新结果',
SemanticConsistencyNode:'结构约束与 LLM 语义校验 → Boolean/SqlRetryDto',
SqlExecuteNode:'Agent 数据源执行；保存 step_N、推进索引；失败回生成',
PythonGenerateNode:'读取已有 SQL 结果样本生成 Python、增加尝试次数',
PythonExecuteNode:'Sandbox 运行代码；成功/重试/降级输出，不在这里推进步骤',
PythonAnalyzeNode:'解释 Python 输出；写 step_N_analysis 并推进索引',
ReportGeneratorNode:'汇总各 step_N 和 step_N_analysis，原模型报告，清理计划上下文',
HumanFeedbackNode:'审批继续或退回规划；写 human_next_node；超限结束'};
const routes=[
['INTENT_RECOGNITION_NODE','IntentRecognitionDispatcher','classification 非空且不是《闲聊或无关指令》→EVIDENCE；缺失、空、闲聊→END','END'],
['QUERY_ENHANCE_NODE','QueryEnhanceDispatcher','DTO存在，canonicalQuery/expandedQueries 均非空→SCHEMA；否则END','END'],
['SCHEMA_RECALL_NODE','SchemaRecallDispatcher','tableDocuments 非空→TABLE_RELATION；否则END','END'],
['TABLE_RELATION_NODE','TableRelationDispatcher','错误以 RETRYABLE: 开头且 count<3→自身；其他错误→END；无错误且有输出→FEASIBILITY；无输出→END','END'],
['FEASIBILITY_ASSESSMENT_NODE','FeasibilityAssessmentDispatcher','有 DTO 且 requirementType=DATA_ANALYSIS→PLANNER；否则END','END'],
['PYTHON_EXECUTE_NODE','PythonExecutorDispatcher','fallback=true→ANALYZE；成功→ANALYZE；失败且 tries<配置上限→GENERATE；否则END','失败按计数分支'],
['PLAN_EXECUTOR_NODE','PlanExecutorDispatcher','校验通过→PLAN_NEXT_NODE；字符串 END 转 Graph.END；失败 repairCount>2→END，否则PLANNER','校验缺失按 false；下一节点缺失 END'],
['HUMAN_FEEDBACK_NODE','HumanFeedbackDispatcher','human_next_node=WAIT_FOR_FEEDBACK→自身；否则返回该字符串（Planner/Executor/END）','缺失 Graph.END；注意 Node 超限写字面 END 未转换'],
['SQL_GENERATE_NODE','SqlGenerateDispatcher','无 SQL 且 count<max→自身；无SQL超限或 Graph.END→END；其他→SEMANTIC','缺少count按max，所以END'],
['SEMANTIC_CONSISTENCY_NODE','SemanticConsistenceDispatcher','Boolean true→SQL_EXECUTE；false或缺失→SQL_GENERATE','false'],
['SQL_EXECUTE_NODE','SQLExecutorDispatcher','SqlRetryDto.sqlExecuteFail=true→SQL_GENERATE；否则EXECUTOR','预期已有空/错误 DTO；null不是受控默认']
];
let gt='flowchart TD\n START((START))\n END((END))\n'+graph.nodes.map(n=>' '+n.key+'["'+n.class+'"]').join('\n')+'\n';
for(let e of graph.normal)gt+=' '+e.from+' --> '+e.to+'\n';
for(let e of graph.conditional)for(let t of e.targets)gt+=' '+e.from+' -.-> '+t+'\n';
doc('S3-graph-topology.md','S3 Graph 完整拓扑与运行路径',[
status,
'VERIFIED：16 个注册 Node，不含 START/END；6 条普通边、11 处条件路由声明；条件 map 展开31条，合计37条有向边（含自环与 END 分支）。不是把11个 dispatcher 算作11条边。机械提取：[graph-inventory.json](graph-inventory.json)。配置入口：'+ref('DataAgentConfiguration.java','public StateGraph nl2sqlGraph'),
diagram('graph-topology',gt),
'## 节点字典',
table(['注册键','作用','完整类/方法/源码'],graph.nodes.map(n=>[n.key,desc[n.class],ref(n.class+'.java',' apply(')])),
'## 普通边',
table(['来源','目标','条件/异常'],graph.normal.map(e=>[e.from,e.to,'正常完成后的固定边；动作抛异常走运行流错误，不是跳往 END 的业务边'])),
'## 条件边与全部可达目标',
table(['来源','路由方法与证据','判断与各目标','默认'],routes.map(([from,d,rule,def])=>[from,ref(d+'.java',' apply('),rule,def])),
'异常共性：dispatcher 抛出的 ClassCastException/反序列化等异常没有统一业务 fallback，向 GraphService 错误流传播。map 不接受的返回字符串不是合法新节点。HumanFeedback 超限字面量 END 与 Graph.END 的值应在 S4 恢复测试中覆盖，不能根据注释宣称已正常结束。',
'## Graph 生命周期',
'构建→NodeBeanUtil async包装→CompileConfig 注册 saver/interruptBefore(HUMAN_FEEDBACK_NODE)→GraphServiceImpl 构造编译→stream 初始 state + RunnableConfig.threadId。暂停后 updateState 写反馈，复制 updatedConfig 并设置 HUMAN_FEEDBACK_METADATA_KEY，stream(null,resumeConfig)；应用没有显式设置 nextNode，恢复位置来自 checkpoint/runtime。stop 先清理订阅，再 release；异常也 release；正常结束仅在无待人工审核时 release。'+ref('DataAgentConfiguration.java','public CompileConfig nl2sqlGraphCompileConfig')+'；'+ref('GraphServiceImpl.java','updatedConfig = compiledGraph.updateState')+'；'+ref('GraphServiceImpl.java','public void stopStreamProcessing('),
'## S2 实际路径',
'OBSERVED：../S2/ui-GQvKVw/summary.json、sse.json 共445事件，10种 streaming nodeName；请求 nl2sqlOnly=true/humanFeedback=false。Intent→Evidence→Query→Schema→TableRelation→Feasibility→Planner→Executor→SQLGenerate→Semantic→SQLExecute(失败)→SQLGenerate→Semantic→SQLExecute(成功)→Executor→END。Executor 的参与由拓扑和步骤推进推断（VERIFIED 路由），没有对应 streaming SSE，因此不能说 S2 只运行10个节点。最后 RESULT_SET 和 complete 不等于完整报告完成。',
'SSE精确区间：Intent 1–3、Evidence 4–27、Query 28–125、Schema 126–128、TableRelation 129–140、Feasibility 141–143、Planner 144、首轮SQL生成145–380、语义381–383、执行384–387（387含Druid错误）、修复生成388–435、语义436–438、执行439–444（444表格）、445 complete。机器提取见sse-path-evidence.json。',
'SQL-only 不是裁剪成一张新 Graph：前置检索仍在，Planner 不调用规划模型而构造单SQL计划，Executor 完成后 END，SqlExecute 跳过图表 LLM，通常不会进入 Python/Report；GraphService还通过 humanFeedback && !nl2sqlOnly 禁用SQL-only人工审核。完整模式才生成多工具计划并汇总报告。S2 未覆盖 Report/Python/人工反馈/金融节点，均 NOT_RUN。',
]);

const stateMeta={
INPUT_KEY:['String','GraphService 初始输入','单次run','间接进入提示','是（canonical回退）'],
AGENT_ID:['String','GraphService 初始输入','单次run','SSE envelope agentId','报告优化配置'],
MULTI_TURN_CONTEXT:['String','GraphService 开始/恢复','单次run','否，提示上下文','间接'],
INTENT_RECOGNITION_NODE_OUTPUT:['IntentRecognitionOutputDTO','IntentRecognition 完成','前置阶段','TEXT/FINAL_ANSWER分支','否'],
QUERY_ENHANCE_NODE_OUTPUT:['QueryEnhanceOutputDTO','QueryEnhance 完成','run','TEXT/JSON片段','canonical query'],
GENEGRATED_SEMANTIC_MODEL_PROMPT:['String','TableRelation 构建语义上下文','run','间接','Planner间接'],
EVIDENCE:['String','EvidenceRecall 检索完成','run','检索显示片段','Planner/SQL间接'],
TABLE_DOCUMENTS_FOR_SCHEMA_OUTPUT:['List<Document>','SchemaRecall','schema阶段/run','摘要片段','间接'],
COLUMN_DOCUMENTS__FOR_SCHEMA_OUTPUT:['List<Document>','SchemaRecall','schema阶段/run','摘要片段','间接'],
TABLE_RELATION_OUTPUT:['SchemaDTO','TableRelation','run','schema展示','Planner/SQL间接'],
TABLE_RELATION_EXCEPTION_OUTPUT:['String','TableRelation 错误/清理','重试周期','错误片段','否'],
TABLE_RELATION_RETRY_COUNT:['Integer','缺省0；TableRelation 重试','schema重试周期','否','否'],
DB_DIALECT_TYPE:['String','TableRelation 数据源方言','run','否','SQL间接'],
FEASIBILITY_ASSESSMENT_NODE_OUTPUT:['FeasibilityAssessmentOutputDTO','FeasibilityAssessment','run','判断片段/最终答案','间接'],
SQL_GENERATE_SCHEMA_MISSING_ADVICE:['String','预留读取；未找到业务写入','未激活','否','否'],
SQL_GENERATE_OUTPUT:['String（SQL或Graph.END）','SqlGenerate 完成','当前SQL步/重试覆盖','SQL','执行结果间接'],
SQL_GENERATE_COUNT:['Integer','缺省0；生成+1，成功/终止重置0','SQL步','否','否'],
SQL_REGENERATE_REASON:['SqlRetryDto','SqlGenerate初始化清空；Semantic/Execute错误','SQL重试周期','重试提示','否'],
SEMANTIC_CONSISTENCY_NODE_OUTPUT:['Boolean','SemanticConsistency','当前SQL检查','校验片段','否'],
PLANNER_NODE_OUTPUT:['String（Plan JSON）','Planner 完成；拒绝重置空','计划版本；Report清null','JSON','是'],
PLAN_CURRENT_STEP:['Integer（1-based列表位置）','PlanProcessUtil缺省1；SQL/Python成功+1','计划；Report清null','非直接','是'],
PLAN_NEXT_NODE:['String','PlanExecutor','当前路由','否','触发报告'],
PLAN_VALIDATION_STATUS:['Boolean','PlanExecutor','校验周期','否','否'],
PLAN_VALIDATION_ERROR:['String','PlanExecutor/Human拒绝','修复周期','间接Planner','间接'],
PLAN_REPAIR_COUNT:['Integer','缺省0；校验失败/人工拒绝+1','run（非每步重置）','否','否'],
SQL_EXECUTE_NODE_OUTPUT:['HashMap<String,String>（step_N JSON / step_N_analysis）','SQL/PythonAnalyze复制后回写','跨步骤累积；Report清null','RESULT_SET/分析片段非全map','是'],
SQL_RESULT_LIST_MEMORY:['List<Map<String,String>>','SQL成功结果data','最近SQL','表格派生','非报告主存储'],
PYTHON_IS_SUCCESS:['Boolean','PythonExecute 完成','Python步','执行提示','经analysis'],
PYTHON_TRIES_COUNT:['Integer','PythonGenerate计数','Python重试','否','否'],
PYTHON_FALLBACK_MODE:['Boolean','Execute降级写true，未见显式false重置','Python步','降级提示','analysis'],
PYTHON_EXECUTE_NODE_OUTPUT:['String（stdout或错误）','PythonExecute 完成','Python步','TEXT','经PythonAnalyze'],
PYTHON_GENERATE_NODE_OUTPUT:['String（Python代码）','PythonGenerate 完成','Python步','PYTHON','间接'],
PYTHON_ANALYSIS_NODE_OUTPUT:['流式输出承载键；done更新结果map，不保证保留String','PythonAnalyze 返回generator','瞬时流/结果map留存','TEXT','经step_N_analysis'],
IS_ONLY_NL2SQL:['Boolean','GraphService 初始参数','run','否','控制是否到达Report'],
HUMAN_REVIEW_ENABLED:['Boolean','GraphService初始；Human批准false/拒绝true','run','审核事件','否'],
HUMAN_FEEDBACK_DATA:['Map<String,Object>','GraphService恢复更新','审核恢复','请求不是节点SSE','间接'],
TRACE_THREAD_ID:['String','GraphService 初始参数','run','threadId另由请求封装','否'],
RESULT:['String（报告）','Report完成','最终结果','MARK_DOWN','报告本身'],
FINAL_ANSWER:['String','前置节点提前回答','最终回复','FINAL_ANSWER','不等于RESULT'],
human_next_node:['String','HumanFeedbackNode','审核路由','否','否'],
SCHEMA_RECALL_NODE_OUTPUT:['Flux<GraphResponse<StreamingOutput>> 信封；非完成后的schema DTO','SchemaRecall返回','瞬时流','schema展示','实际数据用两个Document列表']
};
doc('S3-graph-state-dictionary.md','S3 全局 State 字典',[
status,
'## 统计口径与更新规则',
'39 个显式 REPLACE 键 + 未注册路由键 human_next_node + 未注册流信封键 SCHEMA_RECALL_NODE_OUTPUT = 41 个实际使用键。39个注册键中 PYTHON_ANALYSIS_NODE_OUTPUT 也是流信封，不可把41解释为41个持久业务字段。DATASOURCE_ID 用于Document metadata，不计入Graph State。节点名、事件名、图名不是 State Key。定义：'+ref('Constant.java','public static final String INPUT_KEY'),
'表中类型为完成后逻辑值；许多 Node.apply 先用相同键返回 Flux<GraphResponse<StreamingOutput>>，FluxUtil 在 done 返回真正增量，不能把 Reactor Flux 当金融持久 DTO。所有39键 REPLACE，不会自动深合并结果Map；结果累积必须 new HashMap<>(existing) 后 put。human_next_node 未显式注册策略，需依赖引擎默认更新行为并覆盖恢复测试。',
'Checkpoint 列统一说明：各活动键均属于可保存的 OverallState map；是否在某 checkpoint 存在取决于执行时点、null清理及 streaming完成状态。注册 reducer 不会自动初始化字段。SSE 不是 State 自动广播，下表只列消费/展示渠道；Checkpoint round-trip 未在 S3 运行。',
table(['常量/实际key','类型（完成后）','初始化/写入概述','生命周期','SSE','Report'],Object.entries(stateMeta).map(([k,v])=>[k+' / '+usage[k].value,...v])),
'## 每键定义、注册、写入及读取的可追溯索引',
'以下定位包含每一次非 import 使用，逐行保留读写语句；多行 Map.of 的第二行可为 continuation，必须结合相邻行读取。完整类名由 source-index.json 的 class 字段关联。没有显式写入的字段不虚构初始化。',
...Object.entries(usage).map(([k,v])=>'### '+k+'\n\n'+table(['完整类、方法','源文件及行号','读/写/注册/定义语句'],v.uses.map(u=>[file(u.file).class+'；'+enclosingMethod(u.file,u.line),'['+u.file+':'+u.line+']('+path.join(src,u.file).replaceAll('\\','/')+':'+u.line+')',u.code]))),
'## 金融结果复用决定',
'PROPOSED：不增加 State Key。按原 SQL_EXECUTE_NODE_OUTPUT 的 step_N 存 ResultSetBO-compatible JSON，所有 amount 使用十进制 String，evidenceIds 使用 JSON数组字符串或可验证列表字符串字段；保留金融业务DTO只在服务内使用，不把自定义 Java 对象塞入 checkpoint。结果Map可承载，需适配器约束列名与来源、版本、范围。PLAN_CURRENT_STEP 与该结果在同一次 done 更新；不改 SQL_RESULT_LIST_MEMORY，避免伪装成 SQL 明细。详细设计和 Python消费者约束见 extension-design。',
]);

doc('S3-planner-analysis.md','S3 Planner 协议与增量扩展',[
status,
'## 调用与协议',
'VERIFIED：PlannerNode.apply 选完整/SQL-only分支，流完成后以 trim 后 JSON String 写 PLANNER_NODE_OUTPUT；PlanProcessUtil.getPlan 使用 BeanOutputConverter<Plan> 转为 DTO。Planner 不负责执行工具。'+ref('PlannerNode.java',' apply(')+'；'+ref('PlanProcessUtil.java','public static Plan getPlan'),
table(['层级','实际字段/类型','依据'],[
['Plan','thought_process:String；execution_plan:List<ExecutionStep>',ref('Plan.java','class Plan')],
['ExecutionStep','step:int；tool_to_use:String；tool_parameters:ExecutionStep.ToolParameters',ref('ExecutionStep.java','class ExecutionStep')],
['ToolParameters','instruction:String；summary_and_recommendations:String；sql_query:String。不是 Map，不支持任意 List/Map 参数',ref('ExecutionStep.java','class ToolParameters')]
]),
'工具 JSON 值是 SQL_GENERATE_NODE / PYTHON_GENERATE_NODE / REPORT_GENERATOR_NODE；它们不同于前端 nodeName 的 SqlGenerateNode 等 Java simpleName。现有 DTO toolToUse 只是 String，真正白名单在 Executor；Prompt 描述不是服务端强校验。'+ref('PlanExecutorNode.java','SUPPORTED_NODES'),
'## Prompt 输入与校验边界',
table(['输入','来源'],[
['user_question','canonical query；修复时包装 previous_plan/validation_feedback'],
['schema','TABLE_RELATION_OUTPUT SchemaDTO → PromptHelper.buildMixMacSqlDbPrompt'],
['evidence','EVIDENCE'],
['semantic_model','GENEGRATED_SEMANTIC_MODEL_PROMPT（拼写为上游原样）'],
['plan_validation_error','PLAN_VALIDATION_ERROR格式化'],
['format','BeanOutputConverter<Plan>.getFormat()生成 schema说明']
]),
'源码：'+ref('PlannerNode.java','private Flux<ChatResponse> handlePlanGenerate')+'；模板：'+ref('data-agent-management/src/main/resources/prompts/planner.txt','# 工具契约')+'。模板要求只读SQL、连续step、报告最后、不得编造数值；Executor 当前未完整强制连续step与报告最后，不能把模板要求描述成校验已实现。',
'JSON格式/工具参数错误由 Executor.buildValidationResult 增加 repairCount，dispatcher 决定再规划或结束。LLM连接/流错误与校验错误不同：可能直接到 GraphService.handleStreamError，并不会保证自动修复。BeanOutputConverter 对未知 JSON 字段的依赖默认行为本阶段没有运行验证，因此不能作为安全边界；S4 对金融计划使用原始JsonNode显式字段白名单。',
'SQL-only：'+ref('PlannerNode.java','private Flux<ChatResponse> handleNl2SqlOnly')+' → '+ref('Plan.java','nl2SqlPlan')+'；不应通过修改该快捷分支偷偷插入金融步骤。人工拒绝清空旧计划，写 validation_error、step=1、repair+1；下一轮使用反馈重新规划。批准则 review=false 返回 Executor。',
diagram('planner-classes','classDiagram\n class PlannerNode {\n  apply(state)\n  handlePlanGenerate(state)\n  handleNl2SqlOnly(state)\n }\n class Plan {\n  String thoughtProcess\n  List executionPlan\n }\n class ExecutionStep {\n  int step\n  String toolToUse\n  ToolParameters toolParameters\n }\n class ToolParameters {\n  String instruction\n  String summaryAndRecommendations\n  String sqlQuery\n }\n PlannerNode --> Plan : schema and JSON\n Plan *-- ExecutionStep\n ExecutionStep *-- ToolParameters\n PlanProcessUtil --> Plan : convert\n PlanExecutorNode --> PlanProcessUtil : validate'),
'## S4 最小协议扩展（PROPOSED）',
'ToolParameters 增加可选 FinancialMetricRequest financial_metrics 字段（typed对象，内部 List<String> metric_codes），保留现有字符串字段。不要把整套 ToolParameters 改成 Object/Map。金融请求只允许 metrics、period、scope、currency、fixture_id；不接收金额、SQL、数据源凭证、tenant或任意文件路径。',
'Planner prompt 增加受服务端能力开关生成的 financial_tool_contract 区块，普通 Agent 填空并保持原工具集合；开启时加唯一 FinancialMetricNode 契约及“指定六指标必须走确定性工具、不能SQL/Python代算”优先规则。PlannerNode 与 Executor、FinancialMetricNode 三处使用相同服务端授权判断；只改prompt不够。',
'完整模式候选计划：',
'~~~json\n{"thought_process":"使用已确认POC交易范围，由确定性工具计算后汇总。","execution_plan":[{"step":1,"tool_to_use":"FINANCIAL_METRIC_NODE","tool_parameters":{"financial_metrics":{"metric_codes":["M001","M002","M011","M012","M013","M028"],"period":"2026-01","scope":"GROSS","currency":"CNY","fixture_id":"POC-202601-v1"}}},{"step":2,"tool_to_use":"REPORT_GENERATOR_NODE","tool_parameters":{"summary_and_recommendations":"逐项引用计算结果和交易证据，不重新计算或编造金额。"}}]}\n~~~',
'financial_metrics 内 List 支持必须由新增 DTO、schema 和运行校验共同提供；当前上游并没有该字段。未知指标/字段/重复step/非法scope在执行前拒绝，纳入有限修复；用户拒绝或重规划必须清理失配的旧金融结果。'
]);

doc('S3-plan-executor-analysis.md','S3 执行器、SQL 修复与终止',[
status,
'## 原执行器的真实推进机制',
ref('PlanExecutorNode.java','public Map<String, Object> apply')+'：每次进入都反序列化并校验整个计划。列表不能空；支持工具限定三项；SQL/Python要求instruction非空，Report要求summary非空。人工审核优先于当前步骤路由。PLAN_CURRENT_STEP缺省1，以 executionPlan.get(currentStep-1) 选择步骤，不按 step 字段搜索。',
'currentStep>size 时写 step=1，下一节点 SQL-only→END，其余→Report；这不等同验证了最后一步报告。如完整计划缺少显式Report，回退Report取到第1步summary可能null。候选金融计划强制末尾唯一Report，避免依赖这条宽松回退。',
'成功推进由具体执行节点负责，Executor不自行++。SQL在 executeAndStoreResult 写 step_N/step+1；Python在 PythonAnalyze 完成写 step_N_analysis/step+1。'+ref('SqlExecuteNode.java','private ExecutedSqlResult executeAndStoreResult')+'；'+ref('PythonAnalyzeNode.java','updatedSqlResult.put'),
'原 SQL 存储块 catch stateEx 后仍可能保留已推进索引，且 setSqlQuery 作用于临时反序列化 Plan，未见重写 PLANNER_NODE_OUTPUT，不能保证报告拿到sql_query。此为静态风险，不修改上游；金融节点必须先完整构造结果，再一次性返回map，失败不推进。',
'校验失败 repairCount+1；dispatcher >2结束，因此初始失败后最多再修复2轮，不是无限重试。批准人工审核 review=false；拒绝 repair+1，step重置1。错误流与业务END是两种终止：END可能只产生complete而不保证成功业务结果。'+ref('PlanExecutorDispatcher.java','MAX_REPAIR_ATTEMPTS')+'；'+ref('HumanFeedbackNode.java','if (repairCount >= 3)'),
diagram('executor-flow','flowchart TD\n Enter[PlanExecutor] --> Parse[Parse full plan]\n Parse --> Validate[Validate list and every step]\n Validate -->|invalid| Count[repairCount + 1]\n Count -->|at most 2 repairs| Planner\n Count -->|exhausted| END\n Validate -->|valid| Review{human review?}\n Review -->|yes| Pause[interruptBefore HumanFeedback]\n Review -->|no| Select[currentStep minus 1]\n Select --> SQL[SqlGenerate - Semantic - Execute]\n Select --> Python[PythonGenerate - Execute - Analyze]\n Select --> Report[ReportGenerator]\n SQL -->|success step+1| Enter\n Python -->|analysis step+1| Enter\n Report --> END'),
diagram('executor-classes','classDiagram\n PlanExecutorNode --> PlanProcessUtil\n PlanExecutorNode --> ExecutionStep\n PlanExecutorDispatcher --> PlanExecutorNode : reads validation and next node\n SqlExecuteNode --> PlanProcessUtil : addStepResult\n PythonAnalyzeNode --> PlanProcessUtil : currentStep\n ReportGeneratorNode --> Plan : aggregates step keys'),
'## SQL生成、校验与执行',
table(['阶段','方法、调用与结构','依据'],[
['生成','SqlGenerateNode.apply按当前步instruction；retryDto选择首次/修复；Flux收集后sqlTrim；计数和旧失败SQL比较',''+ref('SqlGenerateNode.java','public Map<String, Object> apply')],
['提取','Nl2SqlService.sqlTrim仅MarkdownParserUtil.extractRawText.trim，不是完整SQL解析/安全策略',ref('Nl2SqlService.java','default String sqlTrim')],
['结构','SemanticConsistency先调用SqlUtil.findGeneratedSqlValidationError：多语句或?占位拒绝；解析RuntimeException吞为Optional.empty，让后续路径处理',ref('SqlUtil.java','public static Optional<String> findGeneratedSqlValidationError')],
['语义','构造SemanticConsistencyDTO(schema/evidence/userQuery/current instruction/dialect/sql)，模型判断，false写SqlRetryDto.semantic',ref('SemanticConsistencyNode.java','public Map<String, Object> apply')],
['选数据源','AGENT_ID→DatabaseUtil.getAgentDbConfig/getAgentAccessor；不是取LLM自报datasource',ref('SqlExecuteNode.java','getAgentDbConfig')],
['JDBC','Accessor.executeSqlAndReturnObject→SQL执行器/JDBC；池使用wall,stat（达梦例外），Druid墙可拒绝不合法SQL',ref('AbstractDBConnectionPool.java','String filters =')],
['封装','ResultSetBO: column List<String>、data List<Map<String,String>>、errorMsg；执行结果JSON存step_N',ref('ResultSetBO.java','class ResultSetBO')],
['失败','executeSqlQuery onErrorResume写SqlRetryDto.sqlExecute；SQLExecutorDispatcher回生成；不推进step',ref('SqlExecuteNode.java','onErrorResume')],
['停止','生成次数配置maxSqlRetryCount默认10；执行修复SQL归一化后与失败SQL相同会END；不保证所有错误被重试',ref('DataAgentProperties.java','maxSqlRetryCount')]
]),
'## S2 445事件的故障解释',
'OBSERVED：首次SQL流包含模型示例/SCHEMA等正文；Semantic校验通过后，SQL执行被Druid拒绝。上游sqlTrim只移除Markdown外壳；结构guard在Druid解析异常时放行至既有语义/执行路径，而语义LLM判断不保证SQL语法正确。执行异常写入SqlRetryDto，下一次SqlGenerate使用失败SQL+错误原因调用修复模板，第二次有效查询返回收入1500000、支出400000，原链自动恢复。证据 ../S2/ui-GQvKVw/sse.json（不得把页面上模型错误说明的订单日期当作真实计划需求）。这说明本次恢复成功，不证明所有SQL都可靠或只读安全已经完备。',
'本阶段没有修复SQL提取，也没有重跑模型请求。SQL/Python回归需保留原链，金融结果不走LLM计算，也不绕过现有datasource授权。',
'## 新金融节点接回条件（PROPOSED）',
'Executor白名单和金融参数校验→PLAN_NEXT_NODE=FINANCIAL_METRIC_NODE→Graph条件map包含该键→FinancialMetricNode→固定回边PLAN_EXECUTOR_NODE。成功done同批写完整step_N结果与currentStep+1；不能只返回SSE也不能指望Executor推进。失败抛明确异常到原错误链，默认不自动重试。只读确定性重放使用planHash+scopeHash+数据内容hash；若已完成且指纹一致复用结果、不再次累计；不同计划不得沿用旧结果。状态写入前崩溃允许重复纯计算，不承诺exactly-once数据库副作用。',
]);

doc('S3-report-sse-analysis.md','S3 报告、SSE、前端与 Checkpoint',[
status,
'## 报告输入与调用链',
ref('ReportGeneratorNode.java','public Map<String, Object> apply')+' 读取Plan JSON、canonical query、当前步骤、Agent和HashMap<String,String>执行历史。buildAnalysisStepsAndData按列表位置读取step_N和step_N_analysis，不依赖工具名才聚合；SQL字段只有非空才打印。generateReport经UserPromptService优化配置、PromptHelper构造Prompt，原LlmService.callUser生成。完成写RESULT并清空结果Map/当前步/计划；失败不进入成功done。',
'报告模板输入：userRequirementsAndPlan、analysisStepsAndData、summaryAndRecommendations；见 '+ref('PromptHelper.java','buildReportGeneratorPromptWithOptimization')+' 与 '+ref('data-agent-management/src/main/resources/prompts/report-generator-plain.txt')+'。数据是Prompt上下文，不能把它等同于金额强约束。',
table(['方案','兼容性与代价','结论'],[
['A 原map直接塞任意金融JSON','Report可拼接；SqlResultSetExtractor却按ResultSetBO解释，Python可能忽略/误读；缺少统一证据协议','可试验，不首选'],
['B 金融结果适配器','金融DTO转ResultSetBO-compatible JSON，存step_N；SSE可用原ResultBO；报告做限定的金融证据校验/引用适配','首选；保留原报告生成调用与聚合主流程'],
['C 新ReportContext/State','影响节点读写、serializer、报告及回归，POC没有必要','仅B无法表达复杂版本关系时提交评审']
]),
'## Node→浏览器→持久化',
ref('FluxUtil.java','private static Flux<GraphResponse<StreamingOutput>> toStreamingResponseFlux')+' 将ChatResponse包装StreamingOutput(nodeClass.simpleName)，最后GraphResponse.done(stateDelta)，异常GraphResponse.error。'+ref('GraphServiceImpl.java','private void handleStreamNodeOutput')+' 转为GraphNodeResponse，按TextType标记切换内容类型、过滤标记、分配stepId/attempt。普通非streaming NodeOutput不自动形成节点SSE。',
table(['字段/事件','行为','依据'],[
['GraphNodeResponse','agentId/threadId/nodeName/text/textType/eventType/stepId/attempt/error/complete；业务nodeName是Java类simpleName',ref('GraphNodeResponse.java','class GraphNodeResponse')],
['GraphEventType','NODE_OUTPUT、FINAL_ANSWER、HUMAN_FEEDBACK_REQUIRED',ref('GraphEventType.java','enum GraphEventType')],
['TextType','JSON/PYTHON/SQL/MARK_DOWN/RESULT_SET/TEXT；开始/结束标记由GraphService识别',ref('TextType.java','enum TextType')],
['RESULT_SET','JSON是ResultBO（resultSet+displayStyle），不是只发List；SQL可先表格后图表更新',ref('SqlExecuteNode.java','private Flux<ChatResponse> resultPayloadResponses')],
['complete/error','SSE命名事件；complete还可能表示等待人工输入，不是整业务成功标志',ref('GraphServiceImpl.java','private void handleStreamComplete')],
['浏览器解析','EventSource.onmessage JSON.parse，监听命名complete/error；网络错误另分支',ref('data-agent-frontend-nuxt/app/services/graph/index.ts','new EventSource')],
['展示','按stepId/attempt聚合timeline；未知节点有fallback；ReportGeneratorNode专门处理MARK_DOWN',ref('data-agent-frontend-nuxt/app/stores/chat.ts','response.nodeName ===')],
['表/报告组件','ChatWorkflowTimeline消费RESULT_SET，ChatMessageList抽取report，ChatStreamingReport流式Markdown',ref('data-agent-frontend-nuxt/app/components/chat/ChatWorkflowTimeline.vue','RESULT_SET')]
]),
'持久化不是ReportNode直接插入fin_report：前端完成回调将nodeBlocks序列化为messageType=timeline，通过chatService.saveMessage→ChatController→ChatMessageServiceImpl→ChatMessageMapper→chat_message。报告内容包含在timeline中，刷新时组件解析；FINAL_ANSWER另存text。网络断开/前端保存失败意味着“已经流式展示”不保证历史已落库。'+ref('data-agent-frontend-nuxt/app/stores/chat.ts','const timelineMsg')+'；'+ref('ChatMessageServiceImpl.java','class ChatMessageServiceImpl')+'；'+ref('ChatController.java','class ChatController'),
diagram('sse-report-sequence','sequenceDiagram\n participant N as Existing or Financial Node\n participant F as FluxUtil / Runtime\n participant G as GraphService\n participant U as EventSource / chat store\n participant D as ChatController / MyBatis\n N->>F: stream chunks then done(stateDelta)\n F->>G: StreamingOutput and node completion\n G->>U: NODE_OUTPUT + textType + stepId\n G->>U: complete or error\n U->>D: save timeline / final text\n Note over U,D: Browser save is separate from Graph checkpoint'),
'PROPOSED：金融SSE复用RESULT_SET与TEXT，前端0必改文件；显示中文名称/图标属于可选UX，不计最小清单。仍需S4实测未知nodeName表格展示、历史报告恢复、错误与complete。新页面0。',
'## Checkpoint 依赖证据',
'应用接线：'+ref('DataAgentConfiguration.java','public BaseCheckpointSaver mysqlCheckpointSaver')+' 使用同一Graph serializer、管理DataSource、CREATE_IF_NOT_EXISTS；条件属性type=mysql（缺省）或memory。不存在应用schema.sql里自行定义的checkpoint表。编译interruptBefore(HUMAN_FEEDBACK_NODE)。',
'本地graph-core 1.1.2.2未附源码jar；因此依赖内部结论用 javap 字节码方法和证据行，不伪造Java源码行号：[mysql-saver-bytecode.txt](mysql-saver-bytecode.txt)、[checkpoint-bytecode.txt](checkpoint-bytecode.txt)。类 com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.MysqlSaver（initTables/encodeState/decodeState/loadedCheckpoints/release），com.alibaba.cloud.ai.graph.StateGraph（构造/static initializer），com.alibaba.cloud.ai.graph.checkpoint.Checkpoint。',
'字节码定位（是证据文本行，不是Java源码行）：MysqlSaver.encodeState 124、decodeState 145、loadedCheckpoints 157、release的UPDATE 477、initTables 799、GRAPH_THREAD DDL 830、GRAPH_CHECKPOINT DDL 834、唯一索引 IDX_GRAPH_THREAD_NAME_RELEASED(thread_name,is_released) 838。方法名+类全名可在证据中检索。CREATE_IF_NOT_EXISTS后仍尝试创建索引并仅忽略MySQL 1061重复索引错误，所以“表已存在”不必然免除相关初始化权限。',
table(['表/对象','核对结构与行为'],[
['GRAPH_THREAD','thread_id VARCHAR(36) PK；thread_name VARCHAR(255)；is_released BOOLEAN NOT NULL DEFAULT FALSE；线程名关联RunnableConfig.threadId'],
['GRAPH_CHECKPOINT','checkpoint_id VARCHAR(36) PK；thread_id FK；node_id/next_node_id VARCHAR(255)；state_data JSON；saved_at TIMESTAMP。GRAPH_FK_THREAD引用GRAPH_THREAD并ON DELETE CASCADE'],
['Checkpoint对象','id、state Map<String,Object>、nodeId、nextNodeId'],
['序列化','StateGraph默认SpringAIJacksonStateSerializer；MysqlSaver encodeState调用dataToBytes再Base64存{binaryPayload:...}，decode逆过程；不是直接把Java对象作为普通JSON列解析'],
['加载/释放','按thread_name、未release查询checkpoint，saved_at降序；release标记GRAPH_THREAD.is_released=true。不能把Checkpoint当永久财务审计台账'],
['初始化','MysqlSaver构造即initTables；CREATE_IF_NOT_EXISTS需要管理库建表/索引/引用权限，与业务查询账号权限不同；S2权限故障发生在此层']
]),
'S2建表权限修正与可启动是OBSERVED，S3未执行DDL也没有核对当前在线数据库行。上游FK继续保留，ADR-09只约束自研金融表，不能据此删除checkpoint外键。',
'## 暂停、恢复和重复执行',
'GraphService正常complete先查checkpoint的nextNode是否HUMAN_FEEDBACK_NODE；待审核保留checkpoint，发HUMAN_FEEDBACK_REQUIRED再complete。恢复从请求构造feedback/feedback_content，updateState并加HUMAN_FEEDBACK_METADATA_KEY后stream(null,updatedConfig)。'+ref('GraphServiceImpl.java','RunnableConfig baseConfig')+'；'+ref('GraphServiceImpl.java','private boolean isAwaitingHumanFeedback'),
'HumanFeedbackNode空反馈→WAIT_FOR_FEEDBACK→自环；批准→review=false→Executor；拒绝→Planner、step=1、repair+1；>=3写字面量END。Graph.END在依赖为__END__，而HumanFeedbackDispatcher未转换字面END，静态上存在超限路由不匹配风险；S3不修复，不宣称上游超限分支PASS。',
'持久化state不自动保证进程重启后完整会话恢复：StreamContext在内存，multiTurn context还有独立存储生命周期，客户端必须持有正确thread/conversation/agent。S4应测试重建context、批准/拒绝、停止、断流、跨进程恢复；未执行前全部UNKNOWN。金融节点不改变暂停点、不建立第二saver，只存String/Map/List安全结构，重放纯计算；金融状态round-trip与金额String不丢精度必须测试。',
]);

const J='data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/';
const T='data-agent-management/src/test/java/com/alibaba/cloud/ai/dataagent/';
const add=[
[J+'workflow/node/FinancialMetricNode.java','NodeAction.apply；二次校验服务端能力/范围，调用服务和适配器，复用FluxUtil；完成回写结果并推进step'],
[J+'service/financial/FinancialMetricService.java','纯calculate(List<Transaction>,request)与只读loadPocTransactions(agentId)；Transaction作为嵌套record；BigDecimal六指标，禁止LLM与expected.json'],
[J+'dto/financial/FinancialMetricRequest.java','metric_codes List<String>、period、scope、currency、fixture_id；严格字段及值约束'],
[J+'dto/financial/FinancialMetricResult.java','schemaVersion、planHash、inputHash、范围、六指标Decimal/证据；MetricResult嵌套类型'],
[J+'util/FinancialResultAdapter.java','toStepResultJson/toResultBO/buildEvidenceSection/validateReportReferences；保持ResultSetBO的column/data外壳'],
[J+'properties/FinancialPocProperties.java','@Component/@ConfigurationProperties；enabled默认false、allowedAgentIds、fixtureId；可信服务端配置，禁止从Prompt授权'],
[T+'service/financial/FinancialMetricServiceTest.java','六指标、变异输入、范围/金额/证据测试'],
[T+'workflow/node/FinancialMetricNodeTest.java','done更新、失败不推进、重复执行、关闭开关、非法Agent'],
[T+'util/FinancialResultAdapterTest.java','结果协议、金额字符串、报告引用错误、JSON转义与Python抽取兼容'],
[T+'workflow/FinancialGraphIntegrationTest.java','原Graph受控模型计划、SQL+金融+Report、原SSE、不依赖真实LLM'],
[T+'workflow/FinancialCheckpointIntegrationTest.java','现有MysqlSaver/serializer round-trip、审批/重放、取消、精度；只用隔离测试环境'],
[T+'workflow/FinancialRealModelAcceptanceIT.java','显式启用才运行；真实Planner产生金融步骤与报告引用证据，不将其默认纳入离线单测'],
['data-agent-management/src/test/resources/financial/transactions.csv','复制原fixtures并核验SHA256，仅测试资源'],
['data-agent-management/src/test/resources/financial/expected.json','复制原expected，仅测试断言，生产代码禁止访问']
];
const edit=[
[J+'constant/Constant.java','新增FINANCIAL_METRIC_NODE节点常量；不加State Key'],
[J+'config/DataAgentConfiguration.java','nl2sqlGraph注册Node；Executor条件map加金融目标；金融→Executor普通边；不新建Graph/saver'],
[J+'dto/planner/ExecutionStep.java','ToolParameters增加可选FinancialMetricRequest financialMetrics；保留现有字段及语义，兼容旧构造方式'],
[J+'workflow/node/PlannerNode.java','handlePlanGenerate按trusted Agent capability注入金融契约；SQL-only保持原计划；修复不泄漏金融能力给普通Agent'],
[J+'workflow/node/PlanExecutorNode.java','SUPPORTED_NODES/validateExecutionStep与apply增加金融专属能力、原始字段白名单、范围、连续step、末尾Report校验；重规划时清理不匹配旧结果'],
[J+'workflow/node/ReportGeneratorNode.java','仅金融计划增加Adapter引用校验与确定性证据节；保留generateReport及原Prompt构造/LLM调用/输出事件；普通计划原路径'],
['data-agent-management/src/main/resources/prompts/planner.txt','新增受控financial_tool_contract占位与优先级规则；关闭时不暴露新工具；不是另建Planner'],
[T+'workflow/node/orchestration/PlannerNodeTest.java','关闭/开启契约、schema、SQL-only与修复Prompt兼容'],
[T+'workflow/node/PlanExecutorNodeTest.java','工具路由、非法字段/范围、索引/末步/关闭能力拒绝'],
[T+'workflow/node/ReportGeneratorNodeTest.java','金融金额引用/证据确定性、无金融时旧路径、不伪成功'],
[T+'config/DataAgentConfigurationTest.java','17节点39展开边、路由可编译、原16节点完整保留']
];
doc('S3-financial-node-extension-design.md','S3 金融节点最小扩展设计（候选）',[
status,
'## 可行性及边界',
'PROPOSED：在现有Graph加入一个 NodeAction，经原Planner与Executor路由；数据/结果复用既有接口。没有证据要求重建Agent Runtime、Planner或Graph。首选方案B（结果适配器），零新增State Key、零新增数据库表、零前端必改文件、零Maven依赖变更。候选类均未实现，POC-03及之后仍NOT_RUN。',
'S4范围限定现有POC Agent、已初始化的poc_transaction及固定2026-01/GROSS/CNY范围。服务端 enabled=false默认关闭，allowedAgentIds从可信配置显式开启；普通Agent不能因模型输出FINANCIAL_METRIC_NODE而获得能力。AgentId在本POC是服务器配置的选择约束，不宣称已解决正式多租户认证。正式fin_*权限/版本/快照不在此POC实施。',
diagram('financial-extension','flowchart LR\n Planner["Existing Planner + gated contract"] --> Executor["Existing PlanExecutor + financial validation"]\n Executor --> SQL["Existing SQL chain"]\n Executor --> Python["Existing Python chain"]\n Executor --> Financial["PROPOSED FinancialMetricNode"]\n Financial --> Service["PROPOSED deterministic BigDecimal service"]\n Service --> Adapter["PROPOSED result adapter"]\n Adapter --> State["Existing step_N result map + step advance"]\n State --> Executor\n Executor --> Report["Existing ReportGenerator + scoped reference guard"]\n Report --> SSE["Existing SSE and UI"]\n SQL --> Executor\n Python --> Executor'),
'## 输入、取数和计算协议',
'服务只接受可信Agent关联数据源，经DatabaseUtil既有解析/Accessor执行固定只读查询：从poc_transaction取transaction_id, transaction_date, account_id, direction, cash_flow_type, amount, description；SQL不来自LLM，不接受任意表名或过滤表达式。POC行数少，可读全表再按严格白名单范围筛选；上限/重复ID/日期/字段完整性验证失败即报错，禁止静默截断。在未来大数据量场景应参数化推下范围，本阶段不设计通用查询引擎。',
'请求固定fixture_id=POC-202601-v1、period=2026-01、scope=GROSS、currency=CNY；允许六个已定义指标的非空不重复子集。数据源fixture身份由服务端绑定，不信任客户端自报。每次输入计算内容hash并记录，不能把fixtureId当作数据未变的证明；输入变异测试必须产生相应不同结果而非读取expected。',
'ResultSetBO数据是String，映射金额用new BigDecimal(raw)，校验非空/有限十进制格式/非负/小数不超2位（允许补0，不静默舍入），按direction计算，不从description猜分类；未知direction/cash_flow_type、重复transaction_id、缺失关键字段、非法日期拒绝。对空结果明确EMPTY_INPUT失败，本POC不输出全零伪装正常。只接受POC_ACCOUNT_01；范围外日期过滤后记录excludedCount，错误scope/跨账号请求拒绝。指标结果scale=2，显示toPlainString，任何中间值禁用double。',
table(['指标','确定性公式','fixture预期','证据ID'],[
['M001','sum(amount where direction=IN)','1500000.00','T001,T002,T003'],
['M002','sum(amount where direction=OUT)','400000.00','T004,T005'],
['M011','sum(IN and OPERATING)','1000000.00','T001,T002'],
['M012','sum(OUT and OPERATING)','400000.00','T004,T005'],
['M013','M011-M012（即使请求未包含M011/M012也内部计算）','600000.00','T001,T002,T004,T005'],
['M028','sum(IN and FINANCING)','500000.00','T003']
]),
'fixture为现有 docs/06.upstream/poc/fixtures/transactions.csv（5行）；expected.json只在测试断言读取。证据ID按稳定排序去重；M013证据为两个组成集合并集，不能只列收入。currency=CNY是已确认POC范围，不从不存在的交易currency列臆造。金额原值和分类来源均留在输入hash与证据中。',
'## 结果、State、报告和SSE',
'领域FinancialMetricResult在服务内部包含schemaVersion、fixtureId、period/scope/currency、planHash、inputHash、metrics(code,BigDecimal value,List evidenceIds)。Adapter输出严格ResultSetBO JSON，列包括metric_code,value,currency,period,scope,evidence_ids,fixture_id,input_hash,plan_hash,schema_version；data每格是String，evidence_ids为稳定JSON数组字符串。没有在ResultSetBO顶层增加未知字段，避免SqlResultSetExtractor默认ObjectMapper拒绝。',
'Node完成后 new HashMap<>(existingResults) 写step_N JSON，和PLAN_CURRENT_STEP=N+1同批返回；SSE用原ResultBO/DisplayStyleBO表格壳，TextType.RESULT_SET，nodeName=FinancialMetricNode。不写SQL_RESULT_LIST_MEMORY。Graph增加1节点、2条展开边，候选合计17节点/39边；11个既有dispatcher不必增加金融专用dispatcher，PlanExecutorDispatcher可转发受控PLAN_NEXT_NODE。',
'混合计划：原Python会把所有step_N的ResultSetBO数据当作输入，包括金融指标行；这不应被悄悄视作交易明细。金融POC校验禁止金融结果被后续Python重新计算金额，允许SQL在金融前后独立执行，Report只能使用已验证金融行引用六指标。若产品必须支持金融后Python，另行设计显式输入步骤契约并评审，不在当前最小范围扩张。',
'报告保留原generateReport模型调用和聚合；金融计划局部缓冲模型输出，要求金额引用使用可解析标记（metric code + value），Adapter逐项核验，不允许缺项、值变化、无证据结论。模板提示不能防止全部自由文本改写，POC采取保守规则：金融模式正文不允许额外未绑定的货币数值；校验不通过走原error，绝不把草稿当最终报告。校验通过后附加确定性指标/证据表并作为原ReportGeneratorNode MARK_DOWN输出。代价是金融报告首字延迟增加，普通报告保持流式。校验器覆盖范围必须由评审确认；若只附表而容许矛盾正文，不满足验收。',
'报告Prompt可以通过ReportGeneratorNode追加金融专属指令实现，最小清单不修改通用report-generator-plain.txt。Planner模板必须修改。服务端关闭金融时，报告Adapter不激活。',
'## 重放、失败、人工审核',
'指纹：规范化计划语义（排除thought_process/sql_query等运行态）+步骤位置+固定范围+排序后的交易输入hash。已存在step_N且指纹一致时重复计算不累计，只复用；指纹不一致使该计划金融结果失效并清理旧step结果，保留与当前计划一致的前序数据。currentStep<1/缺step/重复step/末尾非Report在执行前失败。成功才推进，失败不写半成品。',
'现有MysqlSaver保存新结果String，不引入新serializer或FK；纯只读计算允许at-least-once重放。批准/拒绝人工审核沿用原节点；不更改中断点。数据库查询失败/非法输入/报告校验失败走原错误事件，默认无金融自环重试；有意失败不计PASS。原human_next_node END与Graph.END不一致需作为单独上游缺陷评审，最小文件清单未擅自纳入修复。',
'## 测试与回归（均为PROPOSED / NOT_RUN）',
table(['层次','验证输入/触发','应断言'],[
['确定性单测','五行fixture、乱序、T001金额+0.01、负净流出、空/非法/重复输入、未知指标字段范围','六值及证据精确；变异M001/M011/M013同步变化；不读取expected计算'],
['协议/开关','真实DTO schema、原始JsonNode未知字段、普通Agent、SQL-only','金融类型可规划且关闭时拒绝；旧SQL/Python/Report JSON仍可用'],
['节点状态','成功done、查询失败、Adapter失败、重复调用、恢复前后','同批结果+索引；失败不推进；金额String往返无精度损失；无无限循环'],
['受控Graph集成','mock模型产生金融→Report；SQL→金融→Report；坏计划修复及超限','必须经过原16节点体系相应路径/原Executor，不直接调用节点冒充Graph验收'],
['Checkpoint集成','原MysqlSaver隔离库、人工批准/拒绝、重启、取消、同thread并发','pause保留、resume位置正确、无陈旧结果；不可恢复需明确报错'],
['真实模型/浏览器','nl2sqlOnly=false；授权POC Agent；六指标问题','Planner实际输出金融步、SSE nodeName与stepId可见、RESULT_SET/报告/历史完整；错金额强制失败'],
['回归','现有Maven verify；前端既有unit/build；普通Agent开关关闭；S2原SQL问题；Python链','保留原路径与结果；不得用S2历史1712 PASS替代本次改造验证']
]),
'实际测试文件见 change-manifest；测试应使用已有依赖与隔离环境，不借生产/POC已有库自动建表或重置。S3不执行任何新测试。',
'## 风险与退路',
'主要风险：报告自由文本金额校验范围、模型计划字段兼容、上游未强制step顺序、stateMap REPLACE覆盖、人工超限END不匹配、Python fallback=true未显式复位、数据库与checkpoint事务不是一体、输入数据变更后的旧checkpoint。退路：金融能力保持关闭；先验证纯计算及受控原Graph，再真实模型验收。若必须重写Planner/Report主逻辑或引入新Runtime才能通过，停止S4提交评审，不以独立Graph绕过复用目标。'
]);

doc('S3-change-manifest.md','S3 候选改动清单与边界',[
status,
'## 统计',
'全部PROPOSED，当前未创建任何金融Java实现。候选新增14文件＝6生产Java+6测试Java+2测试fixture；修改11文件＝6既有生产Java+1Planner模板+4既有测试Java。总25候选路径。必要上游生产核心改动为6个Java类，不能以行数或比例虚构复用率。若评审改变报告校验策略或修复上游缺陷，重新计数。',
table(['拟新增路径（相对基线根）','目的/类方法与字段'],add),
table(['拟修改既有路径（相对基线根）','方法/字段与目的'],edit),
'## 不需要修改的契约',
'PROPOSED：PlanExecutorDispatcher本来返回PLAN_NEXT_NODE，新增合法Graph map即可；不新增Dispatcher。Plan/PlanProcessUtil主流程、GraphService、FluxUtil、CheckpointSaver、NL2SQL/Python主链、Report模板、前端、POM、数据库脚本0必改；ExecutionStep嵌套DTO增字段可能影响@AllArgsConstructor调用，S4必须检查现有构造使用并提供兼容构造，不能让清单外调用方被动损坏。',
'新Properties使用新前缀和服务器环境配置，默认false；不开新页面/动态配置表。普通Agent/schema不暴露金融字段的严格程度应由S4 schema测试确认：即使DTO全局schema包含可选字段，也必须通过受控工具契约和Executor拒绝未授权调用，若要求schema完全隐藏则需要局部schema裁剪并更新PlannerNode测试。',
'所有既有修改路径在本地固定基线已核对存在；新路径必须在S4执行前再次确认未被并行工作占用。本阶段只写evidence/S3；正式staged文档及docs/参考资料哈希由verify脚本比对。',
'## 预期检查顺序',
'S4获批后：先pure service单测→DTO/校验/受控Prompt→注册节点与回边→结果Adapter/SSE→报告引用保护→原Graph受控集成→checkpoint恢复→普通Agent回归→真实模型/浏览器。每一步失败保留失败证据；不依靠跳过测试/伪造模型文本通过POC-03至后续门禁。'
]);

const model=JSON.parse(fs.readFileSync(path.join(root,'docs/05.domain/schema-model.json'),'utf8'));
const dbref=ref('data-agent-management/src/main/resources/sql/schema.sql','CREATE TABLE IF NOT EXISTS agent');
function recommendation(n,d){
 if(['fin_conversation','fin_message'].includes(n))return ['chat_session / chat_message','合并职责候选：复用会话UI与存储接口，金融项目/tenant/snapshot关联需扩展；不直接删候选表'];
 if(n==='fin_config_version')return ['model_config / user_prompt_config / agent','分开保留：上游运行配置≠不可变金融规则版本；可记录配置引用/hash'];
 if(n==='fin_tool_execution')return ['Graph checkpoint / timeline / Langfuse','复用执行入口，保留金融审计索引；checkpoint会release，不能替代审计台账'];
 if(n.startsWith('fin_report'))return ['ReportGenerator / chat_message timeline','复用生成展示；保留金融版本、审批、指标引用与制品，不把聊天记录当法定报告版本'];
 if(n.startsWith('fin_task'))return ['GraphRuntime / checkpoint','复用调度步骤概念；保留业务任务状态机/幂等与审计；异步长期任务整合待验证'];
 if(n.startsWith('fin_metric')||n.startsWith('fin_evidence'))return ['SQL结果step_N / EVIDENCE','保留金融结果与交易证据；上游EVIDENCE是检索文本，不等于证据集合'];
 if(n==='fin_query_projection')return ['Datasource / schema recall / logical_relation','复用查询入口，保留金融投影与snapshot权限约束，不能映射为任意datasource'];
 if(/fin_(tenant|user|role|project_member|user_role)/.test(n))return ['安全配置 / Agent','保留金融授权；Agent不是tenant或用户身份，隔离待验证'];
 if(n==='fin_audit_event')return ['Langfuse / timeline','保留不可替代审计；运行日志不是完整业务审计'];
 return ['Datasource + 原SQL/Schema能力（访问层）','保留金融领域模型；'+d+'无上游同义业务表，可复用访问/分析能力，不合并业务事实'];
}
doc('S3-reuse-matrix.md','S3 上游复用与51张候选表映射',[
status,
'## 上游能力与管理库',
table(['责任','上游真实对象/证据','建议'],[
['Agent','agent / Agent实体与服务；'+dbref,'保留Runtime与Agent配置；增加受控能力，不建金融Agent Runtime'],
['Datasource','datasource、agent_datasource；DatabaseUtil/Accessor','保留连接与schema能力；业务金融表不是管理库替代'],
['知识','agent_knowledge / business_knowledge；向量存储另层','复用检索，不把知识文档当交易原始证据'],
['语义','semantic_model','复用指标业务描述；金额计算仍确定性服务'],
['关系','logical_relation','复用逻辑schema关联；不自动为fin_*建立物理FK'],
['会话/消息','chat_session/chat_message；ChatSessionService/ChatMessageService','复用对话、timeline、历史；项目/租户绑定另评审'],
['Checkpoint','graph-core MysqlSaver 的 GRAPH_THREAD/GRAPH_CHECKPOINT','保留，区别于永久执行/业务审计'],
['执行记录','step_N状态、timeline、Langfuse；schema.sql无独立tool_execution表','金融tool_execution可作审计桥，不重复实现运行引擎'],
['配置','model_config/user_prompt_config、agent_preset_question','模型/Prompt运行配置与金融不可变规则版本分责']
]),
'管理库schema共有12个CREATE TABLE：agent、business_knowledge、semantic_model、agent_knowledge、datasource、logical_relation、agent_datasource、agent_preset_question、chat_session、chat_message、user_prompt_config、model_config。checkpoint由依赖初始化；ChatMemory JDBC等依赖自带表不能靠这12表计数排除，当前在线完整schema未核查（UNKNOWN）。',
'## 第09阶段候选模型逐表映射',
'来源 docs/05.domain/schema-model.json 和 sql/01-schema-candidate.sql，共 '+Object.keys(model).length+' 表。以下建议全为PROPOSED，不删除/改名/修改正式模型。ADR-09继续有效：fin_*无物理FK，以logical_references及审计规则保障；上游现存FK保留。候选模型版本/约束是否生产可用不由此次源码复用研究替代。',
table(['候选表','领域/职责','对应上游能力','建议'],Object.entries(model).map(([n,v])=>[n,v.domain+' / '+v.desc,...recommendation(n,v.desc)])),
'## 运行能力复用结论',
'保留原Agent服务、GraphRuntime、16节点、Planner/Executor主流程、知识与Schema召回、SQL自动修复、Python、ReportGenerator模型调用、GraphService/SSE、前端聊天/表格/报告、MysqlSaver/人工审核。扩展只有一个确定性计算节点及其输入/输出边界。FINANCIAL_METRIC_NODE是工具类型，不是第二Agent；6个既有核心Java类的局部修改见change-manifest。',
'待验证：正式项目/租户授权如何绑定Agent/datasource/thread、长期任务与checkpoint生命周期、金融报表版本与聊天消息存储的关联、51表中候选重复责任最终合并。S4 POC不应提前建这51表，也不预先宣称第11阶段建库可开始。'
]);

fs.writeFileSync(path.join(out,'candidate-changes.json'),JSON.stringify({add:add.map(x=>x[0]),edit:edit.map(x=>x[0]),productionAdd:6,productionEdit:7},null,2));
fs.writeFileSync(path.join(out,'source-anchors.json'),JSON.stringify(anchors,null,2));

doc('S3-summary.md','S3 交付总结与技术评审入口',[
status,
'## 交付结论',
'S3源码分析与候选详细设计已形成，可进入技术评审；不等于S4已获实施批准，也不等于金融能力已验收。官方固定SHA：'+sha+'。S2的POC-01/02按用户确认及既有证据保持PASS；POC-03及后续NOT_RUN。本次未改Java/Prompt/POM/Graph/数据库，没有提交或推送，完成后停止。',
table(['项目','核对结果'],[
['基线','独立source副本735个tracked文件与固定SHA一致，23精确+712仅CRLF；没有.git，不能称其独立Git工作区clean'],
['正式工程','HEAD '+baseline.rootHead+' / dev；17 staged文档保留；unstaged tracked diff为空'],
['分析范围','409个非测试相关文本文件建索引；核心16节点、11dispatcher与运行/前端/数据库链逐项定位；依赖内部用本地1.1.2.2字节码'],
['Graph','16 nodes（不含START/END）；6普通边+31展开条件边=37；11处条件路由声明'],
['State','39显式REPLACE键；加human_next_node与SCHEMA_RECALL_NODE_OUTPUT合计41实际使用键；其中含2个Flux信封，不能全当持久业务字段'],
['候选变更','新增14＝6生产Java+6测试Java+2测试资源；修改11＝6既有Java+1Planner模板+4既有测试；不新增State/表/页面/依赖'],
['渲染','8张可编辑Mermaid源图；Windows PATH未找到dot/mmdc，未安装工具；SVG未渲染（NOT_RENDERED）'],
['本阶段验证','见verification.json与commands.md；验证源码身份、引用路径/行号、文件清单、图计数和保护约束；未重跑应用与模型']
]),
'## 核心结论',
'Planner用固定ToolParameters DTO，当前只含字符串字段，List金融指标需显式增量扩展。Executor每次校验全计划，用1-based列表位置选择步骤，成功由SQL/Python节点推进；工具白名单与Graph map必须同步加入金融类型。报告读step_N/step_N_analysis，可用适配器复用；流通过FluxUtil→GraphService→现有EventSource和timeline。',
'SQL-only仍走原前置检索和Graph，但Planner生成单SQL计划、不调用规划模型，完成即END，GraphService禁止人工审核，SqlExecute跳过可选图表生成。完整模式才覆盖多工具、Python/Report/人工审核。S2 445事件仅验证SQL-only路径；第二次SQL修复成功不是金融及完整报告的验收。',
'金融节点可行性：PROPOSED 可用一个NodeAction+确定性BigDecimal服务+DTO/Adapter，在原Graph推进并复用SSE/报告。原Agent Runtime、Graph Runtime、检索、SQL/Python、报告生成主调用、前端与Checkpoint均保留；必须局部改造Constant、Graph配置、ExecutionStep、PlannerNode、PlanExecutorNode、ReportGeneratorNode和Planner模板。未发现需要独立金融Graph/Planner的依据。',
'## 必须评审及尚未验证',
'1. 报告金额引用保护采用金融模式局部缓冲+校验+确定性证据节，需认可首字延迟与保守拒绝策略；只把JSON放Prompt不足以保证金额准确。\n2. 人工审核超限字面END与Graph.END(__END__)不一致是静态缺陷风险，尚未运行复现；决定是否单列上游修复，不能隐含扩大S4清单。\n3. 当前节点未强制连续step/最后Report、Python fallback标志没有显式复位、SQL结果写入异常仍可能推进；金融路径要防护，普通路径风险列入回归。\n4. 新金融结果的MySQL checkpoint往返、重启恢复、同thread并发、断流与拒绝重规划均NOT_RUN；checkpoint不等于永久业务审计。\n5. 真实模型工具选择、金融表格展示/历史落库、完整报告和金额校验NOT_RUN。未知JSON字段的转换器默认行为不作为授权边界。\n6. ES 7.17.20与上游client8.18.0兼容性未验证，不强制接入。正式tenant/project/thread授权与51表职责冻结属于后续评审。',
'## 全部文档',
table(['文件','内容'],[
['[S3-source-analysis.md](S3-source-analysis.md)','基线、模块、包、Bean与扫描范围'],
['[S3-graph-topology.md](S3-graph-topology.md)','完整16节点、37边、11路由及S2差异'],
['[S3-graph-state-dictionary.md](S3-graph-state-dictionary.md)','39注册/41使用键、类型/生命周期、逐项源码读写索引'],
['[S3-planner-analysis.md](S3-planner-analysis.md)','Prompt、DTO、协议与候选金融参数'],
['[S3-plan-executor-analysis.md](S3-plan-executor-analysis.md)','路由、步骤、SQL/Druid自动修复与终止'],
['[S3-report-sse-analysis.md](S3-report-sse-analysis.md)','报告A/B/C、浏览器持久化、checkpoint与人工恢复'],
['[S3-financial-node-extension-design.md](S3-financial-node-extension-design.md)','六指标/取数/确定性/报告保护/重放/测试设计'],
['[S3-change-manifest.md](S3-change-manifest.md)','14新增+11修改候选文件及方法'],
['[S3-reuse-matrix.md](S3-reuse-matrix.md)','12上游管理表、51候选金融表与复用职责'],
['[S3-summary.md](S3-summary.md)','本评审入口']
]),
'## 图纸与机器证据',
fs.readdirSync(path.join(out,'diagrams')).filter(x=>x.endsWith('.mmd')).map(n=>'- [diagrams/'+n+'](diagrams/'+n+')').join('\n'),
'机器证据：baseline-verification.json、source-index.json、source-anchors.json、state-usage.json、graph-inventory.json、candidate-changes.json、checkpoint-bytecode.txt、mysql-saver-bytecode.txt、sse-path-evidence.json、verification.json。可重复执行只读分析脚本collect.cjs/write-docs.cjs/verify.cjs；collect会重写取样基线，因此日后不应先重跑collect再用新快照证明旧保护状态。',
'## S4 准入判断',
'CONDITIONAL：源码扩展机制与最小方案已具备，足够开展技术评审；待用户确认本候选方案及上述边界后才实施S4。S4开始仍需核验基线、保留S2环境、准备授权模型与隔离测试环境、确认金融实验Agent白名单。S3不预先宣称POC-03至后续PASS，不自动进入S4。'
]);


