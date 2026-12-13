---
title: Gorson-DataAgent 第11.3.2阶段集中闭环任务书
type: task
topic: phase11
status: PROPOSED
created: '2026-12-13'
version: '1.0'
tags:
- DataAgent
- SpringAI
- Migration
- TechnicalValidation
---
# 第11.3.2阶段 C方案集中闭环及验收任务书 V1.0

## 1. 目标与边界

收到用户明确执行指令后启动。本轮以11.3.1的可运行C为基础，集中解决兼容语义、真实恢复、必要数据层及供应链证据，不重复无关技术探针、不自动进入11.4。基线dev `e7ffa0ab2851cfa273dca4e65de5769f2cc066af`；POC `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`。C候选 JDK21 / Boot4.1.3 / AI2.0.3 / Alibaba2.0.3.0；MySQL8.4.13 / Flyway12.4.0；ES8.19候选。读取11.3.1原任务书、V2.1架构、技术债与本轮独立Review。沿用 `docs/07.detailed-design/phase11/`，不新增一级目录。

仅允许正式/POC工程之外的新RUN_ID实验副本、专用缓存、隔离容器与合成数据；允许可信依赖和隔离扫描工具下载。禁止外部真实模型、真实业务数据、修改正式工程/历史证据/冻结POC/现有容器数据库、Git写操作、B/D自动实施、删除测试/降低断言/关闭安全校验。不向第三方上传源码、配置、日志、凭证或扫描制品。公开漏洞库/依赖元数据可读；凭证不写可分享产物。正式工程仅新增 `evidence/Phase11/11.3.2/`，任务文档由用户预先解压。用户在执行期间不要暂存或改受保护文件；发现变化记录并暂停对账，不替用户回滚。

生产源码限额仍为相对固定dev累计≤20文件/500增删行；POM/配置/测试单列。以同一换行规范、完整源目录、固定基线计算，保存raw与规范化diff；当前可见生产Java原始diff371行，未证明完整，不能默认剩余预算或重置额度。确认全量累计后再实施；超限或需核心重写则停止，交人工裁决。禁止为实验提前实现整套fin业务、授权系统、报告系统。

## 2. K01 复现与保护（P0）

- 新RUN_ID，读取原始11.3.1 C完整副本、实际POM/配置、启动命令、模型fixture、SQL与测试脚本；旧RUN不得覆盖。若不存在，基于固定dev重放完整patch并记录无法复现处。
- 正式、POC、历史evidence、参考资料前后SHA256清单（含ignored，排除.git及明确再生目录和本轮输出），Windows/WSL统一Git工具链与换行；HEAD/index/staged/unstaged分别取证，已有暂存文档不可变。保存现有容器ID/状态/卷/digest；新资源独立回环，不能改旧MySQL容器/旧实验卷。
- 补归档11.3.1缺失的原有证据（若可取得，只复制到新目录；无则NOT_VERIFIED，不重建历史快照冒充原始）。最终完整源清单、无vectorstore排除的diff、POM/配置、jar SHA256、命令和时间绑定；保存候选版本矩阵。根目录与模块POM都包含。核对303源码与固定基线300的差异、177测试源计数，不猜原因。

## 3. K02 模型、工具与向量过滤适配（P0）

| 验收ID | 任务 | 通过条件 |
|---|---|---|
| T01 | 工具注册及动态解析 | A/C实际容器的旧/新契约对比；静态ToolCallbackProvider、可解析Bean工具、同名优先级、未知名明确失败；不将MCP server工具误加入内部工具；实际工具调用参数/结果/调用次数可核验 |
| T02 | 带tool_call的真实应用 | 本地确定性OpenAI HTTP fixture返回tool_calls并收到tool result，实际Spring AI resolver/tool execution经过C；覆盖至少一个真实平台可用工具；不得仅mock resolver或独立demo冒充；MCP关闭时零外部调用，若动态MCP为V0.3则明确关闭及负例，未来启用门禁保留 |
| T03 | 动态模型契约 | 实际SDK的chat同步、流式、embedding（非恒定向量），model/baseURL/API key、配置变更、代理及认证、超时/重试/401/429/5xx、stream usage；可观察请求路径/头（脱敏）/body/响应 |
| T04 | 自定义路径兼容 | 旧completionsPath/embeddingsPath与新SDK规则逐项比较；默认路径、带/v1 baseURL、非标准路径；可无损规范化则验证，不能支持的明确拒绝并记录迁移方案；不能仅告警后静默使用其他端点 |
| T05 | MetadataAwareSimpleVectorStore | 核对目标实际源码及JAR API；真实非恒定向量、findByFilter与按条件ID删除；两组metadata、组合条件、非法/空过滤、limit、删除后对方数据不变；禁止排除vectorstore差异 |

按真实目标API设计必要适配，保留Planner/Executor/Report/SSE及工具安全语义。不存在于V0.1的正式工具/租户域服务，只允许测试夹具或最小隔离封装验证可行性；不能据此宣布TD关闭。

## 4. K03 平台回归及构建质量（P0）

- 最终C fresh compile/test/verify（至少真实相关测试执行，尽可能全量；明确外部依赖跳过原因及数量）；恢复checkstyle/spotless/javaformat等原有质量门禁或等价经评审配置，记录JaCoCo；不能删原测试、永久禁用检查、放宽断言制造PASS。若无法恢复，记录阻断及所需依赖。
- 保留已成功普通SQL链路，针对本轮变化做回归；确认16节点/37边拓扑（单路径11节点非全图），实际节点与状态契约、结构化计划、失败传播、SSE完成/取消/重连。以同一输入对照A，SQL与事实一致。原SQL结果PAID=3/REFUND=1、mock报告却2/1/1，须修正fixture并测试错误报告识别；正式事实渲染TD-003仍按后续业务阶段门禁，不在这里重写ReportGenerator。
- 固定POC六指标/金融节点契约若已有本轮可取得直接证据则归档，否则在独立探针中补验证；不合并POC源码、不将S5历史冒充C新测。未覆盖的金融扩展适配风险明确移交，不声称金融功能已验收。

## 5. K04 Graph / ChatMemory / 授权可行性（P0）

| 验收ID | 任务 | 通过条件 |
|---|---|---|
| P01 | 真实恢复ID | 请求逻辑thread_name、Graph实际物理thread_id、SSE threadId、C/task绑定及checkpoint_id/seq映射均记录；解释旧选中b1314353…却返回679198d1…；如果新线程，明确是新跑非恢复 |
| P02 | 暂停→进程重启→恢复 | 使用真实DataAgent应用及可恢复暂停点，确认持久状态，停止进程，重启同库，同一逻辑线程恢复，验证续跑状态而非仅旧记录仍在；记录PID、节点与checkpoint前后差异 |
| P03 | 并发与反馈 | 不同线程并发已通过可复用；补同一逻辑线程并发首建、同会话任务争用、有效/重复/过期反馈、释放复用；屏障+独立连接，明确只有授权的业务推进发生 |
| P04 | 租户边界 | 最小实验授权封装/集成测试，两租户两项目两会话，非法持有实际threadId不能读/恢复/反馈/取消，未绑定/撤销拒绝；实际现有未授权路由如仍能绕过须记录并隔离，禁止暴露；明确实验封装≠正式全量鉴权，TD-001/017未关闭 |
| P05 | ChatMemory | 使用目标JAR实际saveAll/replace等契约；同秒顺序、并发同conversation、不同conversation隔离、重启、回滚、合法重复内容；确认序列语义及丢更新/重复风险 |

禁止未经证据向第三方ChatMemory表直接添加唯一键/主键。若现有并发语义不满足，验证可行的应用层串行/版本幂等方案或登记明确启用约束；若必须改第三方DDL，提交ADR与兼容评估先审。业务事实与审计独立于ChatMemory。正式租户鉴权、fencing及完整业务任务实现留后续阶段；技术验证不可用“尚未开发”假称测试通过。

## 6. K05 数据库与权限补证（P0）

复用61+6迁移成功及51个金融DDL一致的既有证据；不重复单纯表计数。原任务DB01–06逐项映射。缺失原始日志可在本轮新实验库补：
- 实际C JAR运行三表DDL与迁移SHOW CREATE TABLE、键/索引/CHECK/外键来源一致；记录实际迁移JDBC driver与应用驱动（后者jar清单26.10.0），不混淆独立执行器。
- 专用迁移账号（非root）完成迁移、无建库/用户权限；实际运行账号非DDL、无history写、投影账号授权范围；附18/18或扩展矩阵原始执行日志、错误码、真实启动和读写窗口。迁移和运行权限分别验证。缺表/错误结构拒绝，不能自动建表；确认Graph CREATE_NONE和ChatMemory initialize-schema=never有效配置。
- DB02二次migrate、validate及篡改副本checksum负例；DB03 04 SQL 120检查块全跑，合法/孤儿/实体非空夹具命中预期；DB04关键PK/UK/CHECK及业务不变量负例；DB05 45→51保数据、03 SQL 138块全跑、旧S不变；DB06废弃库中途失败、恢复/重建及验证。不能用权限矩阵代替DB06。MySQL DDL不假定事务回滚。
- 仅操作新隔离库，不动保留的旧11.3.1卷。记录实际脚本hash、迁移版本、账号角色，所有凭证脱敏。

## 7. K06 ES及前端（P1，启用门禁）

独立ES8.19已测基础读写，复用证据。真实C依赖8.18 client接独立8.19服务端，查实际版本/镜像digest/官方兼容政策；真实DataAgent VectorStore路径用固定非恒定向量、真实维度、topK、metadata隔离、维度负例、删除/更新和重启检索，结果可断言。不要仅curl。IK仅确需时测试，旧7.17迁移需求评估不动现有数据；未测则禁用对应能力。

从固定dev导出前端副本（已有11.3 frozen build可以复用，核对lockfile和未改动），补unit test、生产preview与C同源代理，SSE流式完成、取消/重连、错误/XSS负例；记录lockfile SHA、工具版本、退出码。若前端联调/ES仍部分未验，提出限定启用版本和替代方式，不得宣称完成；若拟作为V0.1必须能力，则不允许无条件放行。

## 8. K07 供应链（P0）

- 真实resolved effective POM、verbose dependency tree、最终运行classpath及构件hash；可下载可信插件到隔离缓存，核对此前dependency:tree失败真实原因（rc=127不必然是插件缺失）。生成标准CycloneDX/SPDX SBOM，区分runtime/test/build、前端lockfile、镜像，并对账467个可见jar文件名与最终制品（数量可变，解释差异）。不以jar清单冒充SBOM。
- 重点查Jackson1/2/3依赖路径、序列化契约（时间、BigDecimal、结构化输出、JSON Schema等）、MCP、Netty、victools及其他覆盖版本；双栈可有明确兼容边界，不必盲目统一。
- 使用可信扫描器和有日期的漏洞数据源，记录工具版本/数据库更新时间/扫描范围/失败；对发现做版本适用性与可达性评估、缓解与例外责任。生成许可清单及NOTICE义务，含Flyway edition、驱动、前端及镜像。数据库不可达时保留NOT_VERIFIED，禁止把无结果当无漏洞。高危可达未处理或缺SBOM/许可核验，不得锁定生产版本。禁止自行大版本升级。
- 扫描输出脱敏；只访问公开依赖/漏洞数据，不向扫描服务上传本地源码或敏感文件。

## 9. K08 门禁及交付

严格沿用11.3.1原任务书定义，不重新编号解释：
| 门禁 | 通过要求 |
|---|---|
| G1 | K01与最终保护清单前后相同或有已核实用户偏差；无非授权修改 |
| G2 | K02/K03真实语义兼容、测试、质量门禁、适配累计限额与真实平台可运行 |
| G3 | K05完整DB01–06及真实非DDL应用、权限证据 |
| G4 | K04真实恢复/关键隔离与并发可行性；后续正式业务启用门禁明确 |
| G5 | K07 SBOM/许可/漏洞及关键依赖风险有证据；不得替换为停止保护 |
| P1 | K06实际结果及启用范围；缺口须审议，不默认通过 |

输出 `evidence/Phase11/11.3.2/`：
- `closure-report.md`（K01–K08及原S01–S08/V11-01–08覆盖矩阵，逐个R1–R6/C01–C10，PASS/PARTIAL/FAIL/BLOCKED/NOT_VERIFIED/DEFERRED及证据）
- `platform-migration-assessment.md`（A/C比较、实际累计成本、剩余风险与明确技术取舍）
- `candidate-version-matrix.json`（实际声明/解析/运行/候选版本，正式target仍未锁定）
- `verification-result.json`（G1–G5/P1门禁原口径、测试数量与退出码、风险及后续责任）
- `protected-workspace-check.md` + before/after清单、逻辑index及差异
- 完整可复现patch（含父POM/模块POM、配置、测试及所有源码；路径可移植）、`experiments/`、`logs/`、`sql/`、`sbom/`、`manifest.sha256`（所有发送文件除自身均覆盖，校验后打包脱敏副本）。

保留失败和未验证原始证据；不要补造历史。若门禁仍失败，输出最小剩余阻断、成本、A/B/C比较与可延后能力，停止等待人工裁决；不自动启动11.3.3、11.4，不锁定生产、不提交源码、不移动Tag。通过时也停止，由评审决定是否进入11.4。
