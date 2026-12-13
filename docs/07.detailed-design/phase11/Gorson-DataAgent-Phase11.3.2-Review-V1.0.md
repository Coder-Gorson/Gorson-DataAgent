---
title: Gorson-DataAgent 第11.3.2阶段最终评审与有限收尾
type: review
topic: phase11
status: REVIEW_REQUIRED
created: '2026-12-13'
version: '1.0'
tags: [DataAgent, SpringAI, Migration, TechnicalValidation]
---
# 第11.3.2阶段最终评审与有限收尾 V1.0

## 1. 裁决与固定输入

实验交付 CONDITIONAL_ACCEPTED；C 技术路线可行（真实平台运行及恢复证据成立）；正式技术基线仍 PARTIAL，不锁定生产版本，不自动进入11.4。建议停止扩大框架迁移实验，采用一次有限证据收尾，随后由用户裁决技术基线及启用门禁。不是新增11.3.3任务，不重置500行预算。

固定dev：`e7ffa0ab2851cfa273dca4e65de5769f2cc066af`；POC：`poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`。输入为本次 `11.3.2.zip`（Run ID P11-3-2-20261213T1100）、原11.3.2任务书及V2.1历史设计。未访问本地实验运行目录，不重跑应用。

## 2. 独立复核事实

35个文件（含manifest），34/34条SHA256与字节数一致，未登记文件仅manifest自身。ZIP CRC通过；3个业务/版本/扫描JSON和CycloneDX JSON均可解析。证据完整性不等于测试覆盖完整性。

| 变更 | 新增 | 删除 |
|---|---:|---:|
| 父POM | 4 | 4 |
| 模块POM | 19 | 1 |
| DataAgentConfiguration | 26 | 10 |
| DynamicModelFactory | 88 | 85 |
| MetadataAwareSimpleVectorStore | 264 | 27 |
| SessionEventControllerTest | 5 | 3 |
| 合计 | 406 | 130 |

补丁中生产Java 3文件共500行，达到上限；不代表实验目录全部源码/配置及实际JAR均已与补丁绑定。`changed-files.txt`还列POM备份和vectorstore运行数据，需解释排除口径。自研向量适配器291行占生产变更58.2%，其行为并非单纯API迁移。

## 3. 原口径门禁及证据裁决

以原11.3.2任务书§9为准，不采用gates.json重新定义的G1/G2。

| 门禁 | 原职责 | 评审 |
|---|---|---|
| G1 | 工作区及历史保护 | PARTIAL：报告与原始after索引hash不同，缺完整前后清单 |
| G2 | 平台语义、实际测试、质量门禁、迁移成本 | PARTIAL：实际运行通过；补丁恰500行；工具/路径/回归证据不足 |
| G3 | 完整DB01–06与非DDL运行 | PARTIAL：迁移及权限成功；负例/失败恢复等未见原始证据 |
| G4 | 恢复、并发与隔离 | PARTIAL：同逻辑线程恢复通过；ChatMemory并发失败，租户授权待验 |
| G5 | SBOM、许可、漏洞 | PARTIAL：467项清单存在，构件身份及扫描覆盖未证明，许可未完成 |
| P1 | ES/前端启用范围 | PARTIAL：独立Java检索、生产SSR通过；DataAgent集成及前端SSE未证实 |

## 4. 证据勘误及兼容性

- E01：P02同一物理ID `8eaa31c6…`、逻辑名称 `8490f7a4…`，checkpoint 49–57之后58–65续跑至END，release=1。暂停点实际next_node_id为HUMAN_FEEDBACK_NODE，不是报告所述planner。SSE与数据库共同证明同线程续跑；kill -9和进程PID切换原始日志未附，按报告记录，不宣称独立验证了进程命令。
- E02：`logs/88-mcp-call.txt` 为 success=false，No static resource mcp；不能证明MCP调用通过。`logs/90-k02-mock-requests.jsonl`为空，激活响应只证明模型切换接口返回成功。补真实工具回调与参数/结果，不能用MCP发现代替内部tool_calls。MCP完整功能按V0.3禁用及启用门禁。
- E03：补丁DynamicModelFactory仍仅warnUnsupportedPaths，未转换/拒绝非标准路径。`/x/v1`+标准`/chat/completions`只证明baseURL前缀，不证明任意路径兼容。正式启用仅支持经验证的标准OpenAI兼容路径；自定义路径必须显式拒绝或通过适配，不能静默忽略。
- E04：`logs/93-k02d-filter.txt`为六个表达式结果对照，不是完整租户隔离、删除、并发、持久化和向量维度验证；有ANTLR生成4.13.1与运行4.11.1不一致告警。新适配器自带map、余弦与JSON格式；未检查版本、维度错误返回0、并发删除和非原子持久化需评估。不作为正式金融知识库或生产权限边界。TD-008/001/019保留。
- E05：`logs/94-k03-report.txt`正确展示合成事实，但`logs/93-p02-resume.sse`仍有旧错误报告2/1/1。两者不同运行路径，不否定续跑；事实渲染验收仍PARTIAL。未见本轮fresh compile/test/verify、Surefire、Checkstyle、Spotless、JaCoCo结果，不将历史测试或test-compile计为C通过。
- E06：专用迁移账号日志确认0.1.0与0.2.0成功，权限12/12。68物理表=51 fin+13上游+2 Graph+1 ChatMemory+1 Flyway；V0.1为61业务及运行表+1 Flyway=62。120条只读审计零违规不等于负例通过，未见138条全量审计、checksum篡改、重复迁移及故障恢复；无SQL原件与实际应用配置的完整归档。保留45→51方案。
- E07：前端frozen build和SSR成功，独立ES探针8维knn.filter成功；不证明真实应用VectorStore、真实1024维（具体模型维度以选定配置为准）、授权或SSE联调。
- E08：G1报告索引 `1e15a774…` 与after日志 `f75ca344…` 不同；可能不同工具或时间采集，但不可直接认定一致。报告称快照在实验目录，发送包不含前后原始清单；无证据指向恶意或未经授权修改，仍需对账。
- E09：gates.json多处引用不存在的文件（10-app-start.log、94-k03-report-assert.txt、production-files.txt、95-k05-db04.txt、96-k05-migrate-accounts.txt），需改为实际证据路径而不覆盖原件。

## 5. ChatMemory 正式处理方向（设计建议）

在maxMessages=1000的并发探针下160次尝试、153成功返回、7死锁、最终20行；相对尝试缺140行，相对成功数少133行（精确消息身份仍需验证）。这是读—合并—整会话保存的并发语义风险，不是单纯无主键。合法重复文本不是幂等失败的充分证据，幂等以请求/消息身份定义。

保留JDBC ChatMemory及第三方DDL，禁止并发直接写同会话。V0.1采用单实例部署+业务会话任务门禁+覆盖所有memory入口的会话级串行化；锁覆盖完整读/合并/保存，不在LLM网络等待期间持有数据库事务。不同会话可并行。死锁时仅在独立新事务中有限重试并重新读取，避免重放整个Agent；业务幂等依据稳定请求ID。多实例需共享锁/事务协议及fencing（TD-006）。业务事实、chat_message审计不以可淘汰的memory窗口为唯一来源。若正式实现仍未验收，禁止启用该并发写路径。

此为后续详细设计决策建议，不是已实现的适配。补验可使用隔离测试夹具，不改生产源码和DDL；如果须改源码，先提交预算审批。建议在Phase13/14落实、Phase16验收、Phase17/18启用前验证。P03/P04租户/反馈门禁仍在TD-001/017/006约束内。

## 6. 供应链必须先纠正构件身份

SBOM中467个组件均有PURL，但456个namespace与artifactId完全相同（个别可能合法，整体模式明显可疑），例如 `pkg:maven/spring-boot/spring-boot@4.1.3`，正确坐标应为 `pkg:maven/org.springframework.boot/spring-boot@4.1.3`。`pkg:maven/elasticsearch-java/elasticsearch-java@8.18.0` 应为 `pkg:maven/co.elastic.clients/elasticsearch-java@8.18.0`。无组件hash/许可字段，亦无依赖关系。`osv-vulnerabilities.json`只有空数组，无法核对实际请求坐标、每批响应及失败数。控制组有命中只能证明链路可用，不能证明其余467项识别正确。因此撤销“无已知漏洞已验证”判定，状态NOT_VERIFIED（非认定存在漏洞）。

按实际JAR内META-INF/maven/**/pom.properties与resolved依赖树提取GAV，必要时对照本地POM，冲突/缺失单列；处理classifier和同名构件；输出JAR hash、正确PURL及依赖图，重新生成SBOM。对后端运行包、前端lockfile、计划发布镜像分别扫描，保存时间、工具版本、正确请求坐标、响应摘要、失败明细及高风险处置。许可优先查POM、LICENSE/NOTICE、上游发布元数据，按SPDX规范化；未知不默认Apache、不擅自认定合规。区别实验/开发与公开分发；未完成许可及安全评审不得生产发布。不能仅补MANIFEST。

参考标准：Maven coordinates（https://maven.apache.org/guides/mini/guide-naming-conventions.html）；PURL Maven definition（https://github.com/package-url/purl-spec/blob/main/docs/types/definitions/maven-definition.md）。

## 7. 有限收尾建议（待人工批准，不自动执行）

不新建11.3.3，不重新升级版本，不重开500行预算，不重跑已经具有充分证据的MySQL、Graph恢复、ES独立探针和前端构建。采用一次原11.3.2补证，优先复用真实既有日志；不存在的证据明确NOT_VERIFIED，不伪造历史。输出至 `evidence/Phase11/11.3.2-closeout/`，新目录保存，不改原件。

| ID | 最小任务 | 出口 |
|---|---|---|
| E1 | 现存实验副本完整patch/POM/config/JAR hash及G1清单对账 | 同一Windows Git和同一口径；原始缺失单列；修正证据索引 |
| E2 | 目标C测试/质量结果与工具、路径证据 | 先归档已执行日志；没有则针对不改变生产源码的真实verify/必要回归执行；测试失败如实登记；路径不支持和MCP禁用列明确门禁 |
| E3 | 数据及恢复已测范围与遗留项 | 归档原SQL/迁移/账号证据，标注DB负例/138审计/P03/P04；不重测已通过项；确认ChatMemory串行化责任及启用门禁，可用独立探针验证可行性 |
| E4 | 重建可识别SBOM、重扫OSV、许可清单 | 构件身份与范围准确、完整错误记录、可复核扫描；未知许可及风险不能视为PASS |

E1–E4只允许只读取证、隔离缓存及测试夹具，禁止正式工程/POC/历史证据修改、真实外部模型、Git写、第三方DDL改造、自动实施B/D。保留旧实验现场；若需新增实验，使用新的独立RUN_ID。若不能完成，提交最小失败原因/所需资源，停止，不自动增加轮次。

建议交付4份：`closeout-summary.md`、`corrected-gates.json`、`artifact-and-protection-manifest.json`、`supply-chain-assessment.md`，另附原始或新验证日志、修正SBOM及许可清单。不得声称通过未做的测试。以G1保护、G2语义与质量、G3 DB、G4恢复隔离并发、G5供应链原口径填写，并独立记录P1启用门禁。

## 8. 第11阶段推进建议

C作为开发技术路线优先候选，不回退A/B，不直接生产冻结。用户裁决后可在11.4固化经验证的版本组合及未启用功能的条件性设计基线，但G5正确扫描与许可评估、G2真实测试等未闭环前不宣布生产版本合规或验收通过。正式业务启用前关停或关闭相应TD；未开发的租户任务/报告/并发功能不在框架迁移实验中提前实现。所有历史证据留本地；本评审文档可按原 `docs/07.detailed-design/phase11/` 路径管理。未执行本地或Git操作。
