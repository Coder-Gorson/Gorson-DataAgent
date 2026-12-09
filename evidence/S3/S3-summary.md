---
title: "S3 交付总结与技术评审入口"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 交付总结与技术评审入口

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 交付结论

S3源码分析与候选详细设计已形成，可进入技术评审；不等于S4已获实施批准，也不等于金融能力已验收。官方固定SHA：27e7baa85db868a7364a977031f8f705d5988f1c。S2的POC-01/02按用户确认及既有证据保持PASS；POC-03及后续NOT_RUN。本次未改Java/Prompt/POM/Graph/数据库，没有提交或推送，完成后停止。

| 项目 | 核对结果 |
| --- | --- |
| 基线 | 独立source副本735个tracked文件与固定SHA一致，23精确+712仅CRLF；没有.git，不能称其独立Git工作区clean |
| 正式工程 | HEAD 68494f10e59d6169167e564568b122fc24156079 / dev；17 staged文档保留；unstaged tracked diff为空 |
| 分析范围 | 409个非测试相关文本文件建索引；核心16节点、11dispatcher与运行/前端/数据库链逐项定位；依赖内部用本地1.1.2.2字节码 |
| Graph | 16 nodes（不含START/END）；6普通边+31展开条件边=37；11处条件路由声明 |
| State | 39显式REPLACE键；加human_next_node与SCHEMA_RECALL_NODE_OUTPUT合计41实际使用键；其中含2个Flux信封，不能全当持久业务字段 |
| 候选变更 | 新增14＝6生产Java+6测试Java+2测试资源；修改11＝6既有Java+1Planner模板+4既有测试；不新增State/表/页面/依赖 |
| 渲染 | 8张可编辑Mermaid源图；Windows PATH未找到dot/mmdc，未安装工具；SVG未渲染（NOT_RENDERED） |
| 本阶段验证 | 见verification.json与commands.md；验证源码身份、引用路径/行号、文件清单、图计数和保护约束；未重跑应用与模型 |

## 核心结论

Planner用固定ToolParameters DTO，当前只含字符串字段，List金融指标需显式增量扩展。Executor每次校验全计划，用1-based列表位置选择步骤，成功由SQL/Python节点推进；工具白名单与Graph map必须同步加入金融类型。报告读step_N/step_N_analysis，可用适配器复用；流通过FluxUtil→GraphService→现有EventSource和timeline。

SQL-only仍走原前置检索和Graph，但Planner生成单SQL计划、不调用规划模型，完成即END，GraphService禁止人工审核，SqlExecute跳过可选图表生成。完整模式才覆盖多工具、Python/Report/人工审核。S2 445事件仅验证SQL-only路径；第二次SQL修复成功不是金融及完整报告的验收。

金融节点可行性：PROPOSED 可用一个NodeAction+确定性BigDecimal服务+DTO/Adapter，在原Graph推进并复用SSE/报告。原Agent Runtime、Graph Runtime、检索、SQL/Python、报告生成主调用、前端与Checkpoint均保留；必须局部改造Constant、Graph配置、ExecutionStep、PlannerNode、PlanExecutorNode、ReportGeneratorNode和Planner模板。未发现需要独立金融Graph/Planner的依据。

## 必须评审及尚未验证

1. 报告金额引用保护采用金融模式局部缓冲+校验+确定性证据节，需认可首字延迟与保守拒绝策略；只把JSON放Prompt不足以保证金额准确。
2. 人工审核超限字面END与Graph.END(__END__)不一致是静态缺陷风险，尚未运行复现；决定是否单列上游修复，不能隐含扩大S4清单。
3. 当前节点未强制连续step/最后Report、Python fallback标志没有显式复位、SQL结果写入异常仍可能推进；金融路径要防护，普通路径风险列入回归。
4. 新金融结果的MySQL checkpoint往返、重启恢复、同thread并发、断流与拒绝重规划均NOT_RUN；checkpoint不等于永久业务审计。
5. 真实模型工具选择、金融表格展示/历史落库、完整报告和金额校验NOT_RUN。未知JSON字段的转换器默认行为不作为授权边界。
6. ES 7.17.20与上游client8.18.0兼容性未验证，不强制接入。正式tenant/project/thread授权与51表职责冻结属于后续评审。

## 全部文档

| 文件 | 内容 |
| --- | --- |
| [S3-source-analysis.md](S3-source-analysis.md) | 基线、模块、包、Bean与扫描范围 |
| [S3-graph-topology.md](S3-graph-topology.md) | 完整16节点、37边、11路由及S2差异 |
| [S3-graph-state-dictionary.md](S3-graph-state-dictionary.md) | 39注册/41使用键、类型/生命周期、逐项源码读写索引 |
| [S3-planner-analysis.md](S3-planner-analysis.md) | Prompt、DTO、协议与候选金融参数 |
| [S3-plan-executor-analysis.md](S3-plan-executor-analysis.md) | 路由、步骤、SQL/Druid自动修复与终止 |
| [S3-report-sse-analysis.md](S3-report-sse-analysis.md) | 报告A/B/C、浏览器持久化、checkpoint与人工恢复 |
| [S3-financial-node-extension-design.md](S3-financial-node-extension-design.md) | 六指标/取数/确定性/报告保护/重放/测试设计 |
| [S3-change-manifest.md](S3-change-manifest.md) | 14新增+11修改候选文件及方法 |
| [S3-reuse-matrix.md](S3-reuse-matrix.md) | 12上游管理表、51候选金融表与复用职责 |
| [S3-summary.md](S3-summary.md) | 本评审入口 |

## 图纸与机器证据

- [diagrams/executor-classes.mmd](diagrams/executor-classes.mmd)
- [diagrams/executor-flow.mmd](diagrams/executor-flow.mmd)
- [diagrams/financial-extension.mmd](diagrams/financial-extension.mmd)
- [diagrams/graph-topology.mmd](diagrams/graph-topology.mmd)
- [diagrams/java-packages.mmd](diagrams/java-packages.mmd)
- [diagrams/maven-modules.mmd](diagrams/maven-modules.mmd)
- [diagrams/planner-classes.mmd](diagrams/planner-classes.mmd)
- [diagrams/sse-report-sequence.mmd](diagrams/sse-report-sequence.mmd)

机器证据：baseline-verification.json、source-index.json、source-anchors.json、state-usage.json、graph-inventory.json、candidate-changes.json、checkpoint-bytecode.txt、mysql-saver-bytecode.txt、sse-path-evidence.json、verification.json。可重复执行只读分析脚本collect.cjs/write-docs.cjs/verify.cjs；collect会重写取样基线，因此日后不应先重跑collect再用新快照证明旧保护状态。

## S4 准入判断

CONDITIONAL：源码扩展机制与最小方案已具备，足够开展技术评审；待用户确认本候选方案及上述边界后才实施S4。S4开始仍需核验基线、保留S2环境、准备授权模型与隔离测试环境、确认金融实验Agent白名单。S3不预先宣称POC-03至后续PASS，不自动进入S4。
