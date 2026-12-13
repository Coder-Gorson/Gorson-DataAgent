---
title: 第11.2阶段技术选型评审
type: technology-review
topic: 企业智能流水分析与现金流尽调
status: proposed-for-review
created: '2026-12-10'
version: '1.0'
phase: '11.2'
tags: [DataAgent, SpringAI, 技术选型]
---

# 第11.2阶段技术选型评审 V1.0

> 11.1 盘点验收：CONDITIONAL_PASS（接受并记录核验边界）。本文件提出第11.2阶段评审建议与第11.3验证范围，不是正式依赖锁定、生产许可或编码任务。待用户确认；第11.4依据实测固化。

## 1. 固定输入与独立复核

- 正式 dev：`e7ffa0ab2851cfa273dca4e65de5769f2cc066af`；POC：`poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`。以11.1日志为证，本轮未重新登录本地环境。
- V2.1设计：`docs/06.upstream/phase10.2.1/` 的 Phase11-Inputs、TD登记册、System-Architecture、Database-Design、ADR-10。108项功能、V0.1/0.2/0.3=57/38/13、D/S/A/R/C契约及POC参考均不变。
- 上传 `Phase11.zip`：21文件、未压缩总计1,636,737 B，ZIP CRC校验通过；两份JSON可解析；20项清单所列文件大小与SHA256全部一致（verification-result自身不在自身清单）。42个技术条目目标均为TBD。依赖树1235行、482个非omitted唯一坐标（含scope/classifier）、90处 omitted for conflict 标记，不等于90个已确认运行故障。
- 941行保护清单逐字节一致，大小和为12,721,577 B，TSV SHA256 `981421c22a333d5fc057c54497d0ff44ed16b404b52ce9219651ca29ab6ff5f2`。证明该清单范围在采样时间之间无差异，不是全磁盘或全过程写入证明。
- I01/I08保护范围降为有条件接受：实际清单无任何 `evidence/` 路径；保护报告§6“历史证据4文件已跟踪”与清单、/evidence/规则矛盾。前快照19:24:48晚于19:22–23的部分取证；未取得完整前后索引哈希原件。11.3前先覆盖旧证据、全部输入、索引以及HEAD，允许输出独立目录。不得回填伪造历史快照。
- 基线差异勘误：日志01显示 `68494f1..e7ffa0a` 为135个设计文档资产新增与 `.gitignore` 修改（136文件）；任务书两文件在暂存区，参考件未跟踪，不能算HEAD差异。

## 2. 11.1报告勘误与新增风险

| ID | 原报告/发现 | 裁决及影响 | 原始定位 |
|---|---|---|---|
| C01 | 保护历史证据、索引完全不变 | 941文件结果成立；历史证据和索引哈希未完整证明，前快照晚于部分操作。保留历史报告，新增勘误。 | logs/11-protected-baseline-before.tsv、before.txt；protected-workspace-check.md §6；logs/01 |
| C02 | Graph索引DDL带IF NOT EXISTS | 实际字节码为 `CREATE UNIQUE INDEX IDX_GRAPH_THREAD_NAME_RELEASED ON GRAPH_THREAD(thread_name, is_released)`，没有IF NOT EXISTS；捕获1061重复索引名错误。启动DDL权限风险更具体，必须测试实际索引形状及CREATE_NONE。 | logs/07a-graph-core-javap-MysqlSaver.txt，initTables |
| C03 | 同一thread_name释放后可复用 | UNIQUE(thread_name,is_released)只能同时容纳一个已释放和一个未释放记录；第二次释放同名线程可能冲突，且checkpoint按saved_at DESC无稳定并列排序。不得复用逻辑线程标识，实测同名重用、释放、恢复。 | logs/07a，RELEASE_THREAD、SELECT_CHECKPOINTS |
| C04 | ChatMemory同毫秒顺序风险 | 原DDL为TIMESTAMP无小数精度，默认秒级；ORDER BY timestamp无确定次级排序；saveAll为事务内删除后批插。必须测试同秒消息、并行更新、窗口一致性；不得直接依赖为审计消息源。 | logs/08-chat-memory-jar.txt、08a-chat-memory-javap.txt |
| C05 | 启动需CREATE/ALTER | 实际CREATE TABLE与CREATE INDEX；按真实操作测CREATE/INDEX等权限，不凭静态报告推断必须ALTER；迁移账号与运行账号分离。 | logs/07a、08 |
| C06 | MCP 0.14.0 | mcp及mcp-core为0.14.0，同时mcp-spring-webflux、mcp-json及mcp-json-jackson2为0.17.0；实际混合版本，不是统一降级。禁止只强钉单个jar掩盖冲突。 | logs/06 |
| C07 | Windows不可构建、WSL无Node | 当前PATH的Maven/Java组合不可用于正常编译；Windows已有JDK21，可显式JAVA_HOME；本次WSL shell未定位Node，不证明机器未安装任何Node。按当前观测选择WSL后端/Windows前端。 | logs/02、03、09 |
| C08 | 5项未验证 | 5组主缺口+verification-result.unverified实际9条；包含DashScope、Milvus、Redis用途、digest、Windows JDK17定位。无须重跑11.1；统一追踪而非抹去差异。 | 两JSON、inventory-report §8.2/9.1 |
| C09 | LICENSE即合规、无NOTICE即不合规 | Apache-2.0仓库许可已识别，不代表482构件均合规；是否需NOTICE取决于原始NOTICE及再分发义务。 | report §7.1 |
| C10 | Graph/ChatMemory三表已确认 | 实际JAR候选DDL和POC库三表存在性确认；未获得新目标库的SHOW CREATE TABLE及功能/权限实测。U-03 JAR定位静态完成；U-02/U-04运行验证仍OPEN。 | logs/07/08/10 |
| C11 | 无Redis依赖所以POC中完全没Redis | 已解析后端无客户端是当前依赖证据，容器存在不是集成证明。V0.1暂不引入；独立容器用途不扩展推断。 | logs/06/10 |

## 3. 平台版本策略：区分复现、过渡与生产

截至2026-12-10，官方生命周期与版本矩阵改变了此前“直接沿用POC版本”的前提。Spring Boot 3.4.x OSS维护于3.4.13结束（2025-12-18发布声明）；3.5.x最后OSS版本3.5.16于2026-06-25发布。Alibaba 1.1.2.2发布基线为Spring AI 1.1.2 + Boot 3.5.8，而本项目是Boot 3.4.8。MySQL 8.0.46已于2026年4月到EOL；ES 7.17于2026-01-15结束支持。这些不是已有漏洞检测结论，也不等同商业支持终止。

| 方案 | 组合 | 优点 | 代价/约束 | 建议 |
|---|---|---|---|---|
| A 原POC技术线 | Boot3.4.8 / AI1.1.2 / Alibaba1.1.2.2 / MySQL8.0.46 | S5已有实测，比较基线 | OSS EOL，依赖降级和混合，不能直接作为生产默认 | 保留冻结，只做对照 |
| B 低改动过渡 | Boot3.5.16 / AI1.1.2 / Alibaba1.1.2.2；MySQL8.4 LTS另验 | 更接近Alibaba原发布的3.5系列，较低API迁移成本 | Boot3.5也已结束OSS支持；只能作为受限本地演示/迁移过渡候选，依赖仍须扫描 | 有条件验证，不作为默认生产终点 |
| C 受支持平台候选 | Boot4.1.3 / AI2.0.3 / Alibaba2.0.3.0（官方2.0.x矩阵）；MySQL8.4 LTS | 避免从新项目起即锁定无OSS维护旧平台 | Boot4、AI2、Graph及Jackson等API/自动装配迁移；必须对真实DataAgent验证 | 正式产品优先验证候选 |
| D 更新主线备选 | Boot4.2.0 / AI2.1.0 / Alibaba2.1.0.1（官方矩阵） | 维护周期与新能力 | 刚发布不久，Session API等迁移成本更高 | 不默认启动额外迁移实验；C失败再复议 |

**推荐路线：A保持可复现；11.3优先验证C是否能以可控改动保留DataAgent现有Graph/Planner/SSE/Report等能力，B作降风险过渡备选。** 不因某组件最新就升级。若C验证超出边界，停止、记录API断点和改动量；由用户决定B仅供本地演示、获得受支持维护方案，或单独立项迁移。未经复核不得把B写成生产正式版本。若用户明确仅做学习/演示，可接受B的限定用途；仍不能外推真实银行数据或公网发布。所有候选精确补丁、兼容结果、安全公告及维护策略11.4才锁定。

## 4. D1–D10评审建议

| 决策 | 推荐 | 理由与否决方案 | 条件/验收 |
|---|---|---|---|
| D1 模块组织 | 保留management单模块financial子包、Nuxt | V2.1已定，避免重复Agent与服务拆分 | 不改变108项及Graph编排契约；模块边界测试 |
| D2 迁移工具 | Flyway SQL版本化，独立迁移进程/账号 | 相对Liquibase更贴合已存在MySQL脚本；手工脚本仅应急且有审计。实际effective POM管理flyway-core/mysql 10.20.1只是A基线候选，不是目标安装版 | 目标平台BOM/许可/漏洞/MySQL8.4验证；flyway-core+flyway-mysql同版；validate与checksum；失败修复与备份恢复，不假设MySQL DDL可事务回滚 |
| D3 入口鉴权 | 同源浏览器安全会话+外部API Key；企业IdP/OIDC作为后续接入方式 | 不将用户认证等同agent key；不自研JWT协议；禁止匿名/禁用key旁路 | HttpOnly/Secure/SameSite、CSRF、RBAC/资源授权、SSE重连与撤销负例；具体IdP第15/16设计 |
| D4 凭证 | 自发key单向验证（迁移legacy）；第三方秘密使用外部秘密管理优先，必要时AES-GCM受管信封加密 | 不明文配置、库表或回显；密钥独立于密文并版本化；生产KMS/Secret Manager优先，具体服务待部署环境确定 | 轮换、授权、一次性展示自发key、GET掩码、日志脱敏；开发只用合成凭证 |
| D5 Graph租户隔离 | 应用层授权及独立绑定，不修改三方表 | 服务端生成全局唯一逻辑UUID、独立C/task绑定，禁止客户端任意指定thread访问；不能仅靠前缀或UUID不可猜测 | 校验tenant/project/A/C/task与namespace，映射thread_name与物理thread_id，隔离两租户，释放不复用，恢复/并发CAS；无法安全封装则复议自定义saver |
| D6 ChatMemory归属 | 迁移统一建表，启动禁自动DDL；上下文非审计源 | 既有1.1.2 schema无PK及稳定排序；保留业务消息版本和证据边界 | 1.1.2候选用initialize-schema=never；2.x按实际JAR确认API与DDL变化；同秒排序、并发saveAll、重启、撤销与删除测试；不随意加第三方列 |
| D7 迁移范围 | V0.1部署45张fin表，V0.2增6表 | 与功能分期一致，51预建扩大发布面；保留51完整设计，04只读审计候选 | V0.1实体引用为NULL；118逻辑引用+2空值检查；V0.2增表及跨版本切换后138引用对账；不改原SQL |
| D8 账号权限 | schema迁移/应用运行/投影查询分别授权 | App不持DDL或全局特权；迁移账号不进入在线进程；V0.2动态SQL只读隔离投影 | MySQL最小权限真实试验；Graph CREATE_NONE与ChatMemory关闭初始化后启动；缺表失败关闭；限制GRANT/DDL，禁clean |
| D9 JDK | 正式编译与运行统一JDK21，Maven Wrapper候选3.9.15 | 已有21运行实测；避免8/25混装；原A继续release17/JDK21复现 | 在临时副本单独验证release21、test/生产镜像及wrapper真实发行版、SHA；不改变本机全局PATH |
| D10 回归证据 | 固定Tag对照，补普通SQL同题与多轮恢复 | POC-10保持PARTIAL，1814仅历史S5；不伪造遗失日志 | 11.3做技术恢复/烟测；13–16阶段补同题SQL、业务回归及V01–V19，不因盘点关闭TD |

### 4.1 迁移对象口径

预期V0.1业务/运行对象13+45+3=61张（仅1.x原运行模型且三者同一逻辑管理库时；Flyway历史表单列，不计入业务表）；V0.2为67张。实际目标框架若更换持久化结构，以实际DDL与评审为准，不把这些算术当验收。保留13上游物理FK策略（实际10个FK）、Graph内部FK、自研fin_*零物理FK。种子只发布经版本审核的生产配置，演示seed不入正式迁移。迁移脚本分上游、依赖、金融、配置；版本前缀及history归属在11.3验证，禁止对已执行脚本改checksum，V0.2向前迁移及备份恢复策略另验。

## 5. 组件建议矩阵（目标为候选，不是锁文件）

| 领域 | 当前盘点 | 11.2建议 | 11.3验证要求 |
|---|---|---|---|
| 后端运行/构建 | WSL JDK21.0.13.1、Maven3.9.15；Windows Java8/javac25 | JDK21同编译运行，固定供应商/补丁/digest，wrapper与CI对齐3.9.15候选 | 完整构建、依赖树、插件版本、字节码目标；Windows前端单独工具链 |
| Spring平台 | A组合 | C优先；A对照；B过渡 | 实际DataAgent编译、自动配置、Graph及SSE回归，SBOM及安全维护评估 |
| DB/JDBC | 8.0.46/9.3.0 | MySQL8.4 LTS精确patch待定；驱动由目标BOM优先管理 | 新容器独立数据卷、61对象（按目标DDL调整）、字符集/排序/时区/sql_mode、BigDecimal、CHECK、事务与索引 |
| Mapper/连接池 | MyBatis starter3.0.4/core3.5.17、Druid1.2.22 | 保留MyBatis，Druid兼容SQL AST；池可继续Druid或改Hikari须独立评估，不把解析器与连接池绑定决策 | Boot4兼容starter/驱动、事务、WebFlux阻塞任务调度、SQL解析负例 |
| Graph/ChatMemory | 1.1.2.2/1.1.2 | 保留接口职责，目标JAR随平台 | D5/D6/D8；不可直接沿用1.x物理DDL到2.x；Jackson序列化恢复与版本兼容 |
| 向量持久化 | SimpleVectorStore默认；ES 8.18 client/7.17 server；Milvus SDK2.5.8 | 本地内存仅演示/控制组；优先独立受支持ES8.19.x目标组合、客户端与服务端同受支持版本线，Milvus作备选不同时部署；不降级至7.17作为正式方案 | 新容器而非升级已有ES；索引/维度/相似度、schema检索、重启、隔离及清理；如不满足，复议Milvus/重建策略 |
| Redis/Nacos/Kafka | 独立容器或未使用 | V0.1不引入；任务DB worker、DB checkpoint；缓存需求证据出现后再选 | 检查未启用时应用能启动，避免无效运行依赖 |
| MCP/代码沙箱 | mcp/core0.14 + 0.17组件；sandbox依赖Docker | V0.1/V0.2默认关闭通用MCP与代码执行外部入口；版本统一走目标BOM并验证不可达；V0.3再明确需求 | 依赖路径、链接错误、启用/禁用负例；检查是否仍在运行类路径，不能以关闭开关代替漏洞处置；不挂宿主docker.sock |
| 文件解析/存储 | EasyExcel3.3.4、opencsv2.3、Tika3.2.3/PDFBox3.0.5/POI5.4.1；local/OSS | V0.1只开Excel/CSV、本地受控存储适配器（租户/项目隔离，SHA和大小限额）；评估直接POI+CSV解析或维持现有，显式声明直接使用依赖；V0.2电子PDF，V0.3 OCR/Python/MCP | 合成50MB上限、格式/恶意输入、资源限制、原文/临时文件清理；不得将传递版本视为安全已验；生产对象存储按部署选择 |
| 模型 | POC DeepSeek-V3.2 + bge-m3 | OpenAI-compatible provider适配、配置外置；候选沿用S5模型；不锁第三方可变服务为事实 | 模型ID/版本、维度、限流、超时重试、结构输出，默认mock/合成数据；真实调用需用户授权、无银行真实数据 |
| 前端 | Node24.15.0、pnpm11.9.0、Nuxt4.3.0/Vue3.5.27/Vuetify3.11.8 lock | 保留锁文件作对照，固定Node24 LTS补丁与pnpm实际执行器；目标修订以漏洞/兼容测试为准；调查crypto废弃包使用，按需移除 | 临时副本frozen-lockfile、unit/build、产物、代理SSE/断线、TLS部署测试；不更改原lockfile |
| 观测/日志 | OTel1.43.0、Langfuse disabled | 结构化日志、trace/request ID、计数/延迟；Langfuse默认关闭，真实交易/提示词不外发 | 排除敏感日志，兼容版本由目标BOM验证 |
| 供应链 | Apache-2.0仓库、482构件、90冲突标记 | Maven/前端分开生成CycloneDX或SPDX SBOM；有效维护状态、许可证义务、漏洞扫描与制品校验；锁定镜像digest | 直接/传递、test/runtime分层，扫描时点/数据库版本/误报/缓解清单；高危可达未处置及不明许可禁止生产；不声称当前无漏洞 |

## 6. 11.3验证计划（评审后另发正式任务书）

| 优先级/编号 | 验证项 | 通过标准 | 失败处理 |
|---|---|---|---|
| P0 V11-01 | 保护边界和隔离工作区 | 全部历史evidence、docs、源码、参考件及Git索引前置指纹；复制到临时实验目录；无git写入，输出仅隔离目录及evidence/Phase11/11.3/ | 任何非预期写入停止，报告差异 |
| P0 V11-02 | 平台A对照/C候选（B条件备选） | 真实源码离线/获批联网解析、effective POM、tree、JAR/变更清单、编译与测试；Graph节点、Planner/Executor、Report、SSE、ChatMemory装配契约 | 编译/API不兼容时输出最小迁移清单与可行性；不得偷偷重构/继续升级 |
| P0 V11-03 | MySQL8.4+Flyway空库/重复迁移 | 仅新容器/独立卷；初始化、validate、无重复、故障恢复、45表候选/61对象口径、V0.2增量；检查实际SHOW CREATE TABLE、constraints及审计 | 不修改正式候选原件、未通过则候选不锁定 |
| P0 V11-04 | 迁移账号/最小权限 | CREATE_NONE/关闭ChatMemory自动DDL后，应用运行仅授权DML，缺表安全失败；试验运行账号DDL应被拒绝 | 若依赖强制DDL，复议saver/初始化模式，不给生产运行账号全DDL |
| P0 V11-05 | Graph/ChatMemory | thread_name/物理UUID/C与task映射、同名释放两次、两租户访问、同秒消息、saveAll并发、重启恢复；保留可复核SQL元数据及断言 | 未通过时记录TD-001/009/016，不认定正式隔离/恢复可用 |
| P1 V11-06 | 向量持久化 | ES独立受支持组合；mapping/检索/重启/tenant过滤；原7.17仅必要时只读对照，不原地升级 | ES候选不通过再比较Milvus；禁止仅以HTTP 200认定兼容 |
| P1 V11-07 | 前端生产构建 | 临时副本按锁文件frozen install及unit/build（获批网络/安装），产物校验、SSE代理烟测 | 不修改正式lock；输出失败日志与修复范围 |
| P0 V11-08 | 依赖安全及复现 | Maven与前端SBOM/扫描、许可/NOTICE义务、MCP/Netty/Jackson/JSONSchema收敛分析，镜像digest及来源；列明扫描时间与缺口 | 关键高风险未验证不得生产锁定；工具不可达记NOT_VERIFIED，不伪造结果 |

执行授权说明：11.3允许的下载、临时构建、容器、合成DDL/DML、测试和模型调用权限须在正式任务书列出；本11.2不授权任何实际操作。现有mysql8、es717、其他业务容器/库/卷不得变更；不使用真实流水或已有凭证，不回传秘密。保留失败尝试。所有代码变更只能在实验副本进行，回归与迁移差异必须可审计。若超出隔离边界立即停止。

## 7. 阶段门禁及遗留事项

- 11.1验收：原始CONDITIONAL_PASS保持；补充C01–C11与证据清单。无需重新执行I01–I08。
- 11.2评审：D1–D10候选已提出，待用户批准；未形成最终版本锁。优先验证C、A对照、B本地过渡是本次提出的选择，非用户既定决策。
- 11.3：P0技术可行性通过或有明确经批准的处理方案；前端、向量、依赖安全等缺口明确。若涉及平台升级代价过大，回到11.2决策而非擅自实施。
- 11.4/11.5：锁定实际生效的版本、镜像摘要及迁移策略；形成ADR、兼容矩阵、SBOM及例外。未处置支持周期、安全风险不可声称生产许可。P0未来实现任务仍按V2.1启用门禁，不要求本阶段编码完成。
- 19项债务均未关闭。TD-008/013/015/016/017/018/019为本阶段重点；TD-001/009/012等按原阶段安排。POC-10仍PARTIAL。阶段11不修改PRD、108功能、原V2.1物理模型或历史证据，不自动进入12。

## 8. 来源与时点

内部证据：用户上传Phase11.zip → Phase11/11.1/（inventory-report.md、technology-inventory.json、verification-result.json、protected-workspace-check.md、logs/01–11）；V2.1 Phase11-Inputs §1–7；固定POC Tag。外部官方资料于2026-12-10核对，仅用于生命周期/候选矩阵判断，不证明本地兼容性：

| 来源 | 用途 |
|---|---|
| [Spring Boot 3.4.13 发布](https://spring.io/blog/2025/12/18/spring-boot-3-4-13-available-now/) | 3.4 OSS终止 |
| [Spring Boot 3.5.16 发布](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/) | 3.5最后OSS版 |
| [Spring AI Alibaba 版本与依赖 1.x](https://www.java2ai.com/docs/1.x/versions/) | 1.1.2.2对齐的版本线 |
| [Spring AI Alibaba 2.0.x 版本矩阵](https://www.java2ai.com/docs/2.0.x/versions/) | C候选 |
| [Spring AI Alibaba 当前版本矩阵](https://www.java2ai.com/docs/versions/) | D候选 |
| [MySQL 8.0 Release Notes](https://dev.mysql.com/doc/relnotes/mysql/8.0/en/) | 8.0 EOL |
| [Elastic EOL](https://www.elastic.co/support/eol) | 7.17生命周期 |
| [Elastic Java客户端兼容政策](https://www.elastic.co/guide/en/elasticsearch/client/java-api-client/8.19/introduction.html) | 8.x客户端服务端版本策略 |
| [Spring AI ChatMemory](https://docs.spring.io/spring-ai/reference/api/chat-memory.html) | 关闭JDBC schema初始化的机制，精确版本以JAR验证 |
| [Flyway 文档](https://documentation.red-gate.com/flyway) | 迁移工具能力与版本验证 |

