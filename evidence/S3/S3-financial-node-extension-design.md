---
title: "S3 金融节点最小扩展设计（候选）"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 金融节点最小扩展设计（候选）

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 可行性及边界

PROPOSED：在现有Graph加入一个 NodeAction，经原Planner与Executor路由；数据/结果复用既有接口。没有证据要求重建Agent Runtime、Planner或Graph。首选方案B（结果适配器），零新增State Key、零新增数据库表、零前端必改文件、零Maven依赖变更。候选类均未实现，POC-03及之后仍NOT_RUN。

S4范围限定现有POC Agent、已初始化的poc_transaction及固定2026-01/GROSS/CNY范围。服务端 enabled=false默认关闭，allowedAgentIds从可信配置显式开启；普通Agent不能因模型输出FINANCIAL_METRIC_NODE而获得能力。AgentId在本POC是服务器配置的选择约束，不宣称已解决正式多租户认证。正式fin_*权限/版本/快照不在此POC实施。

[可编辑图：financial-extension](diagrams/financial-extension.mmd)

## 输入、取数和计算协议

服务只接受可信Agent关联数据源，经DatabaseUtil既有解析/Accessor执行固定只读查询：从poc_transaction取transaction_id, transaction_date, account_id, direction, cash_flow_type, amount, description；SQL不来自LLM，不接受任意表名或过滤表达式。POC行数少，可读全表再按严格白名单范围筛选；上限/重复ID/日期/字段完整性验证失败即报错，禁止静默截断。在未来大数据量场景应参数化推下范围，本阶段不设计通用查询引擎。

请求固定fixture_id=POC-202601-v1、period=2026-01、scope=GROSS、currency=CNY；允许六个已定义指标的非空不重复子集。数据源fixture身份由服务端绑定，不信任客户端自报。每次输入计算内容hash并记录，不能把fixtureId当作数据未变的证明；输入变异测试必须产生相应不同结果而非读取expected。

ResultSetBO数据是String，映射金额用new BigDecimal(raw)，校验非空/有限十进制格式/非负/小数不超2位（允许补0，不静默舍入），按direction计算，不从description猜分类；未知direction/cash_flow_type、重复transaction_id、缺失关键字段、非法日期拒绝。对空结果明确EMPTY_INPUT失败，本POC不输出全零伪装正常。只接受POC_ACCOUNT_01；范围外日期过滤后记录excludedCount，错误scope/跨账号请求拒绝。指标结果scale=2，显示toPlainString，任何中间值禁用double。

| 指标 | 确定性公式 | fixture预期 | 证据ID |
| --- | --- | --- | --- |
| M001 | sum(amount where direction=IN) | 1500000.00 | T001,T002,T003 |
| M002 | sum(amount where direction=OUT) | 400000.00 | T004,T005 |
| M011 | sum(IN and OPERATING) | 1000000.00 | T001,T002 |
| M012 | sum(OUT and OPERATING) | 400000.00 | T004,T005 |
| M013 | M011-M012（即使请求未包含M011/M012也内部计算） | 600000.00 | T001,T002,T004,T005 |
| M028 | sum(IN and FINANCING) | 500000.00 | T003 |

fixture为现有 docs/06.upstream/poc/fixtures/transactions.csv（5行）；expected.json只在测试断言读取。证据ID按稳定排序去重；M013证据为两个组成集合并集，不能只列收入。currency=CNY是已确认POC范围，不从不存在的交易currency列臆造。金额原值和分类来源均留在输入hash与证据中。

## 结果、State、报告和SSE

领域FinancialMetricResult在服务内部包含schemaVersion、fixtureId、period/scope/currency、planHash、inputHash、metrics(code,BigDecimal value,List evidenceIds)。Adapter输出严格ResultSetBO JSON，列包括metric_code,value,currency,period,scope,evidence_ids,fixture_id,input_hash,plan_hash,schema_version；data每格是String，evidence_ids为稳定JSON数组字符串。没有在ResultSetBO顶层增加未知字段，避免SqlResultSetExtractor默认ObjectMapper拒绝。

Node完成后 new HashMap<>(existingResults) 写step_N JSON，和PLAN_CURRENT_STEP=N+1同批返回；SSE用原ResultBO/DisplayStyleBO表格壳，TextType.RESULT_SET，nodeName=FinancialMetricNode。不写SQL_RESULT_LIST_MEMORY。Graph增加1节点、2条展开边，候选合计17节点/39边；11个既有dispatcher不必增加金融专用dispatcher，PlanExecutorDispatcher可转发受控PLAN_NEXT_NODE。

混合计划：原Python会把所有step_N的ResultSetBO数据当作输入，包括金融指标行；这不应被悄悄视作交易明细。金融POC校验禁止金融结果被后续Python重新计算金额，允许SQL在金融前后独立执行，Report只能使用已验证金融行引用六指标。若产品必须支持金融后Python，另行设计显式输入步骤契约并评审，不在当前最小范围扩张。

报告保留原generateReport模型调用和聚合；金融计划局部缓冲模型输出，要求金额引用使用可解析标记（metric code + value），Adapter逐项核验，不允许缺项、值变化、无证据结论。模板提示不能防止全部自由文本改写，POC采取保守规则：金融模式正文不允许额外未绑定的货币数值；校验不通过走原error，绝不把草稿当最终报告。校验通过后附加确定性指标/证据表并作为原ReportGeneratorNode MARK_DOWN输出。代价是金融报告首字延迟增加，普通报告保持流式。校验器覆盖范围必须由评审确认；若只附表而容许矛盾正文，不满足验收。

报告Prompt可以通过ReportGeneratorNode追加金融专属指令实现，最小清单不修改通用report-generator-plain.txt。Planner模板必须修改。服务端关闭金融时，报告Adapter不激活。

## 重放、失败、人工审核

指纹：规范化计划语义（排除thought_process/sql_query等运行态）+步骤位置+固定范围+排序后的交易输入hash。已存在step_N且指纹一致时重复计算不累计，只复用；指纹不一致使该计划金融结果失效并清理旧step结果，保留与当前计划一致的前序数据。currentStep<1/缺step/重复step/末尾非Report在执行前失败。成功才推进，失败不写半成品。

现有MysqlSaver保存新结果String，不引入新serializer或FK；纯只读计算允许at-least-once重放。批准/拒绝人工审核沿用原节点；不更改中断点。数据库查询失败/非法输入/报告校验失败走原错误事件，默认无金融自环重试；有意失败不计PASS。原human_next_node END与Graph.END不一致需作为单独上游缺陷评审，最小文件清单未擅自纳入修复。

## 测试与回归（均为PROPOSED / NOT_RUN）

| 层次 | 验证输入/触发 | 应断言 |
| --- | --- | --- |
| 确定性单测 | 五行fixture、乱序、T001金额+0.01、负净流出、空/非法/重复输入、未知指标字段范围 | 六值及证据精确；变异M001/M011/M013同步变化；不读取expected计算 |
| 协议/开关 | 真实DTO schema、原始JsonNode未知字段、普通Agent、SQL-only | 金融类型可规划且关闭时拒绝；旧SQL/Python/Report JSON仍可用 |
| 节点状态 | 成功done、查询失败、Adapter失败、重复调用、恢复前后 | 同批结果+索引；失败不推进；金额String往返无精度损失；无无限循环 |
| 受控Graph集成 | mock模型产生金融→Report；SQL→金融→Report；坏计划修复及超限 | 必须经过原16节点体系相应路径/原Executor，不直接调用节点冒充Graph验收 |
| Checkpoint集成 | 原MysqlSaver隔离库、人工批准/拒绝、重启、取消、同thread并发 | pause保留、resume位置正确、无陈旧结果；不可恢复需明确报错 |
| 真实模型/浏览器 | nl2sqlOnly=false；授权POC Agent；六指标问题 | Planner实际输出金融步、SSE nodeName与stepId可见、RESULT_SET/报告/历史完整；错金额强制失败 |
| 回归 | 现有Maven verify；前端既有unit/build；普通Agent开关关闭；S2原SQL问题；Python链 | 保留原路径与结果；不得用S2历史1712 PASS替代本次改造验证 |

实际测试文件见 change-manifest；测试应使用已有依赖与隔离环境，不借生产/POC已有库自动建表或重置。S3不执行任何新测试。

## 风险与退路

主要风险：报告自由文本金额校验范围、模型计划字段兼容、上游未强制step顺序、stateMap REPLACE覆盖、人工超限END不匹配、Python fallback=true未显式复位、数据库与checkpoint事务不是一体、输入数据变更后的旧checkpoint。退路：金融能力保持关闭；先验证纯计算及受控原Graph，再真实模型验收。若必须重写Planner/Report主逻辑或引入新Runtime才能通过，停止S4提交评审，不以独立Graph绕过复用目标。
