---
title: Gorson-DataAgent 第10.2阶段正式架构基线核验任务
type: implementation-task
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-09'
version: '2.1'
phase: '10.2'
tags:
- DataAgent
- 金融科技
- 架构设计
- POC
---

# Gorson-DataAgent 第10.2阶段 Codex 执行任务 V2.1

> 本任务替代 `Gorson-DataAgent-POC-Freeze-Codex-Task.md`（及其 HTML 版本）的执行指令。此前 POC 归总、提交、推送、50份文档脱敏归档及 Tag 冻结已完成，不再重复执行。本次仅核验 V2.0 正式设计基线，形成第11阶段的输入。设计稿的 V2.0 版本号不因任务指令升级而自动改变。

## 1. 任务目标与边界

以正式工程 `dev` 为主工作区，以固定上游源码和 `poc-v1.0` 为只读证据，核对 V2.0 架构、领域模型、数据库、数据版本与任务、数据流及集成设计。重点消除未经源码确认的假设，建立设计—源码—证据—技术债务的可追溯关系。

只允许读取原代码、文档、Git 对象、现有测试报告，以及在指定新目录生成核验交付物；允许获取远程 Git 对象（fetch）。禁止修改现有业务代码、现有设计原件、数据库、配置、依赖版本及前端锁文件；禁止正式功能开发、新一轮 POC、自动进入第11阶段。发现问题时形成修订建议，由用户评审决定是否修订设计。

## 2. 工作区及固定基线

| 对象 | 固定值 | 用途 |
|---|---|---|
| 正式工程（主工作区） | `D:/workspace/self_study/Gorson-DataAgent` | `dev`，仅新增核验报告 |
| 独立实验工程（可选只读） | `D:/workspace/self_study/Gorson-DataAgent-poc` | 查阅审查清单与必要原始证据，非必须源码入口 |
| 远程仓库 | `https://github.com/Coder-Gorson/Gorson-DataAgent` | `origin`（须先核实实际地址） |
| 上游固定基线 | `27e7baa85db868a7364a977031f8f705d5988f1c` | 原始源码，`main` |
| 正式研发起点 | `68494f10e59d6169167e564568b122fc24156079` | 上次核验的 `dev` HEAD |
| POC 方案提交 | `0c9ee08f65e2e93514e292927b941a2cb5de3545` | 17个原 POC 方案/图纸/fixture |
| POC 实现提交 | `4b72626f9de6e806c0dcd732a5f8387b72dafa95` | 32个代码文件，15修改17新增 |
| POC 文档归档提交 | `8093bd6a518f3f96aa6ff77141f3345c7e2a344c` | 50个脱敏文件，4138行新增 |
| POC 固定版本 | `poc-v1.0` | Annotated Tag，解析后的 commit 必须是 `8093bd6a…` |

远程 Tag 与目标 commit 已核验。旧任务中的实验分支 `poc/financial-node-integration` 与本地原始提交 `59b2771` 只作为迁移历史；不再作为本阶段主基线。现有远程分支名是 `poc`。禁止依赖可移动的 `poc` 分支 HEAD 替代固定 Tag；不得移动、删除或重建 Tag。

## 3. T01 — 前置检查及工作区保护

在正式工程 `dev` 下执行只读检查（若不在 `dev`，停止并报告，不自动切换）。

```bash
pwd
git remote -v
git branch --show-current
git rev-parse HEAD
git status --short
git diff --cached --name-status
git fetch origin
git fetch origin tag poc-v1.0
git rev-parse "poc-v1.0^{commit}"
```

核对 `origin` 地址、Tag 指向、HEAD 与固定 dev 基线。HEAD 与上次记录不同不直接视为错误，但须列出差异；如包含未授权代码变更或影响核验的变更，停止并报告。Tag 不匹配、无法取得固定对象时，停止任务，不自动覆盖引用。

建立前置快照：HEAD、分支、已跟踪文件状态、暂存区树或文件指纹、现有未跟踪资料及证据的文件清单与 SHA256。重点保护 `docs/参考资料/`、`evidence/S2/`、`S3/`、`S4/`、`S4.9/`、`S5/` 以及用户已解压的第10.2阶段设计文档。不得打印内部资料或凭证原值。结束后用同一口径复核，包括未跟踪文件的哈希；不能仅依靠 `git status`（ignored 文件也可能被修改）。

核实此前本地续跑任务 `schedule-4bbeecf0-b64d-4b8b-9297-d166a7746632` 是否仍 active（如有可读管理入口）。无权限则标记 NOT_VERIFIED；如仍 active 且可能写入工程，停止受影响步骤并提示用户处理。不自动关闭任务，不清理 target、容器或原实验目录。

## 4. T02 — 核验冻结版本和证据完整性

以下命令不切换分支、不合并 POC：

```bash
git log -4 --oneline poc-v1.0
git diff --name-status 0c9ee08f65e2e93514e292927b941a2cb5de3545 4b72626f9de6e806c0dcd732a5f8387b72dafa95
git diff --name-status 4b72626f9de6e806c0dcd732a5f8387b72dafa95 "poc-v1.0^{commit}"
git show poc-v1.0:evidence/S5/S5-decision-report.md
git ls-tree -r --name-only poc-v1.0 evidence/
```

- 验证32个代码文件（15修改、17新增）及50个归档文件（42 MD、8 MMD），确认归档提交未改变代码、无非预期文件。必要时对照 S5 final-change-manifest 及原始补丁；不要重新应用补丁到 dev。原补丁 `evidence/S5/patches/s5-full.patch`，预期331441字节、SHA256 `ae7968233f551b4b3a8f8705a9b2ba226befa1600fa75185471228a3042bf1ea`；仅当原文件可读时校验，否则记录缺口。原始提交与集成提交若存在合法配置差异，列出原因，不把文件数量相同等同于字节级一致。
- 如可读取独立 POC 工程的 `evidence/security-review/file-review-manifest.json`，逐一以 `git show poc-v1.0:<path>` 原始字节计算 SHA256 并与 sha256_after 比对（不通过文本读写改变换行符）。用户已反馈远程指纹核验通过，本轮记录复核结果或用户确认状态，不虚构独立复验。审查清单记录50/50、607处路径脱敏；审查报告称592变更行，而脱敏清单去重为586行，作为非阻断审计差异保留；原文件格式解析/渲染及独立 secret scanner 未完全验证。不要将审查报告视为安全保证，不公开原值。
- S5 原始日志报告为1814项测试、0失败/错误/跳过；集成后用户提供 BUILD SUCCESS。若原始集成日志可取得，可复核具体测试数量、覆盖率；缺失则明确区分 S5 原始证据与集成回归结论，不宣称两次测试数量完全相同。
- 仅对实际已公开/候选配置进行本地凭证风险抽查，记录问题类型与路径，不显示原值。若发现真实凭证或内部敏感数据风险，标记阻塞并提示轮换/历史处置；禁止自动重写公开 Git 历史。剩余原始日志、JSON、截图、patch、安全审查文件继续保留本地，不要求再次公开归档。

## 5. T03 — 设计输入与文档一致性核验

检查 `docs/06.upstream/phase10.2/` 是否具备以下文件（未解压时报告缺失，请用户导入原交付 ZIP，不凭空重建）。以原 PRD、固定版功能规格、业务规范为范围约束。

| 设计输入 | 核验重点 |
|---|---|
| `Gorson-DataAgent-System-Architecture-V2.0.md` | 原模块/Graph/Nuxt 复用、金融领域边界、部署与数据面 |
| `Gorson-DataAgent-Domain-Model-V2.0.md` | 业务实体、会话归属、固定版本、授权不变量 |
| `Gorson-DataAgent-Database-Design-V2.0.md` | 51候选表、4调整、47保留、索引及逻辑引用 |
| `Gorson-DataAgent-Version-Task-Design-V2.0.md` | D/S/A/R/C、发布指针、恢复/幂等/租约/fencing |
| `Gorson-DataAgent-Data-Flow-Design-V2.0.md` | 金融事实、消息、业务任务、技术恢复数据所有权 |
| `Gorson-DataAgent-Upstream-Integration-Baseline-V2.0.md` | 原组件/原表复用与金融扩展职责 |
| `Gorson-DataAgent-ADR-10-POC-Baseline.md` | GO（有条件）、证据边界、16项技术债务、固化信息 |
| `README.md`、`schema-model.json`、`sql/`、`diagrams/` | 目录、候选DDL、逻辑引用及设计图一致性 |

特别指出：旧 ADR-10 和任务文档仍描述 POC 尚未提交、实验 HEAD 为官方 SHA，此类内容属于已过时的过程状态，须形成基线信息修订清单。其余 V2.0 架构仍是待核验候选稿，不自动认定用户已批准。维持 ADR-09（自研 fin_* 不设置物理外键），不得据此删除上游既有外键。保持108项功能及版本分配57/38/13，不新增需求，不将 POC 验证的 M028 提前纳入 V0.1。

## 6. T04 — 上游源码及数据库结构专项核验（重点）

分别使用固定上游 SHA 和 `poc-v1.0` 读取源码。优先使用 `git ls-tree`、`git show <ref>:<path>`、`git grep <pattern> <ref>`；必要时使用独立临时只读快照，不在正式工程 checkout POC 或运行其代码。

### 6.1 实际数据库清单

先定位真实 `schema.sql`、初始化脚本、Entity、Mapper/XML、Service、Controller、MysqlSaver 实现或依赖来源。候选文件位置 `data-agent-management/src/main/resources/sql/schema.sql` 必须确认实际存在。不要将旧报告列出的12个表名当作已证实事实。

逐一列出上游管理表及运行时表的实际名称、DDL来源、主键（类型、长度、生成策略）、唯一索引、普通索引、外键/级联、关联键、数据库/Schema归属、建表及初始化时机、读写入口、删除/更新生命周期、鉴权范围。对照 V2.0 中 agent、datasource、agent_datasource、agent_datasource_tables、semantic_model、business_knowledge、agent_knowledge、logical_relation、chat_session、chat_message、model_config、user_prompt_config 及 GRAPH_THREAD/GRAPH_CHECKPOINT 候选清单，逐项标记 MATCH / MISMATCH / NOT_FOUND / NOT_VERIFIED。若运行表由依赖包创建，优先检查固定依赖的源代码或本地 JAR 对应字节码、已知初始化证据，记录版本与来源；不为获取DDL而启动应用或创建数据库。

### 6.2 四张调整表及跨边界引用

| 候选表 | 重点验证 |
|---|---|
| `fin_conversation` | 实际 session/agent ID 与命名空间、绑定创建/失败/撤销、权限校验、会话标题/正文所属、跨资源非原子性 |
| `fin_message` | 实际 message ID、消息生成/保存时机、正文所有权、hash计算口径、更新/删除/保留和证据引用失效 |
| `fin_task` | thread/checkpoint ID 类型、长度、序列化与生命周期；每任务独立thread的可行性、多轮复用、反馈epoch、旧任务恢复、业务/技术事务边界 |
| `fin_query_projection` | datasource ID、实际连接配置/身份、权限撤销、连接池与执行对象同源；不能以 ID 等同于授权 |

给出每个候选绑定字段的来源位置、类型相容性、索引与唯一性、空值及状态约束、可能冲突、建议修订。明确哪些假设需后续运行验证。将全部51张候选 fin_* 表按原 V2.0 复用矩阵复核其保留/调整理由，静态检查4调整/47保留、138条本地逻辑引用、零物理FK、字段与目标唯一键/索引前缀、SQL与schema-model一致性。保留原字典种子 DRAFT；不执行候选 DDL，不连接真实金融数据库。若计数与候选设计不符，以实际核验结果为准并说明差异，不强制修到预期数字。

## 7. T05 — 原工作流复用与产品化边界核验

读取 `poc-v1.0:evidence/S3/S3-reuse-matrix.md`、S3 拓扑/State/Planner/Executor/SSE 分析及 S4/S4.9/S5 的实际代码和验收文档。至少核对以下路径：原 Graph 注册与边路由、ExecutionStep 与 Planner、PlanExecutor、FinancialMetricNode/Service/ResultAdapter、ReportGenerator、NodeIoRegistry、GraphServiceImpl/MysqlSaver、会话/消息/数据源/模型/知识管理接口及 Nuxt SSE 消费。

每项输出：原上游实现位置、POC扩展位置、证据、V2.0候选复用策略、正式化差距、责任阶段。对照原 Graph 16节点/37边与POC 17节点/39边的报告；如从实际注册逻辑得出不同数量，列出口径，不强行匹配。区分技术 checkpoint 与业务任务审计、模型解释与确定性金融事实、原SQL能力与授权金融投影。

约束：不预建六个 Maven 模块，不新建独立金融 Agent 主链。POC固定账户、月份、数据源、Agent、fixture、六项指标及实验配置不得直接成为生产逻辑。V0.1金融动态SQL关闭；V0.2仅在授权投影与资源门禁验证后开放；V0.3金融 Python/MCP 在隔离与安全验收后开放。明确多租户/项目/固定A/撤权、确定性指标和报告、DB侧过滤聚合、分布式租约恢复等产品化门禁，不用POC通过代替正式验收。

## 8. T06 — 技术债务承接与证据账本

逐一处理 ADR-10 中 TD-001 至 TD-016，输出不漏项的承接矩阵：ID、风险、优先级、对应版本/功能门禁、责任阶段、现有证据、未验证内容、可执行退出条件、阻断对象。不要因为 POC 已冻结而关闭技术债务；V0.2/V0.3 特有门禁不无条件阻断 V0.1 设计。

沿用 ADR-10 的审慎证据边界：POC-08 报告事实约束仅有限验证；POC-10 同题 SQL 原始日志缺失（证据完整性 PARTIAL，不等同于 SQL 必然失败）；POC-12 单轮恢复已验证，多轮/多实例/真实取消仍 PARTIAL。保留真实模型失败和重试、长静默、非确定性、向量持久化、前端生产构建等差距。Nuxt dev/headless E2E 不等同于正式前端生产验收，单次耗时不作 SLA。若本地原始证据补足，按实际文件证实后才更新对应评级；不补造报告、日志或成功结果。

## 9. T07 — 第11阶段输入清单（不执行选型）

从固定上游与冻结 POC 的 POM、父POM/BOM、Maven Wrapper、前端 package.json/锁文件、实际S2 effective-pom/dependency-tree及 S5 环境报告中提取真实版本、依赖来源与构建入口，区分声明版本、解析版本、实际运行版本。记录 JDK/Maven/Node/pnpm、Spring Boot/Spring AI/Spring AI Alibaba/Graph、MyBatis/Druid/MySQL、Nuxt及相关客户端。检查上游许可证、NOTICE（如存在）、第三方依赖许可与后续安全评估入口；仅登记缺口，不作合规结论或升级。

对 Redis、ES、VectorStore、MysqlSaver、模型接口适配等记录实际使用/仅容器运行/待验证三类；不要把 ES7.17.20 容器已运行解释为应用客户端兼容。记录第11阶段待选型/待验证事项、前置依赖、可复用已有环境。禁止联网下载依赖、全量重建项目或修改版本作为本阶段默认操作；如确需额外证据，先输出缺口和建议验证方案。

## 10. T08 — 交付与停止条件

所有新核验交付物写入正式工程 `evidence/Phase10.2/`。若目录已有内容，保留旧文件，建立新的版本化子目录并记录实际输出路径。禁止覆盖历史资料、现有设计文档及原安全审查报告。不自动暂存、提交、推送、合并、创建或改动 Tag。报告以 UTF-8 Markdown 为主（包含 YAML frontmatter，代码块标注语言），结构化结果用 JSON；可附离线 HTML，非强制。禁止输出凭证值、未脱敏内部地址或真实流水；本地报告不默认公开。

| 交付物 | 内容 |
|---|---|
| `baseline-freeze.md` | 固定SHA、Tag、32代码/50文档、原始/集成测试与证据缺口 |
| `patch-verification.json` | 实际diff统计、原补丁可用性/哈希、内容比对结果与未验证项（不重新应用补丁） |
| `upstream-schema-inventory.md` | 实际表、字段、ID、索引、外键、生命周期及源码定位；原候选映射差异 |
| `design-consistency-review.md` | 51表及4张调整表、架构/领域/版本/数据流/集成/图纸/DDL一致性核验 |
| `reuse-and-technical-debt-matrix.md` | 组件复用边界、POC证据评级及TD-001～016逐项承接 |
| `design-revision-proposals.md` | 待修改文档/章节、原假设、源码依据、建议修改、影响范围、是否阻断 |
| `phase11-inputs.md` | 固定依赖事实、许可证、运行环境、待选型问题及前置条件 |
| `protected-workspace-check.md` | 前后HEAD、分支、暂存区、原文件及未跟踪证据保护比对 |
| `commit-status.md` | 确认已冻结远程POC、此次无新增Git提交/推送/合并 |
| `verification-result.json` | T01～T08结果、证据引用、未验证项、阻断项、总体结论 |
| `phase10.2-summary.md` | 一页式评审摘要、关键发现及第11阶段进入建议 |

每个事实性结论附证据位置，格式采用 `ref:path:行号/符号` 或 `相对证据路径:章节`，声明来源是上游源码、POC源码、用户确认、本地原始证据还是候选设计。无法证明即标记 NOT_VERIFIED；设计缺陷与证据缺口分别登记，不能用报告自述代替源码核验。

验收门禁：T01～T08 全部有结果，固定基线匹配，全部候选上游表及四张调整表有核验记录，51表及16项技术债务完整覆盖，原工作区未发生授权范围外变更。总体状态仅允许：

- `PASS`：本阶段必要核验均完成，设计无待解决阻断项；非阻断技术债务仍保留。
- `CONDITIONAL_PASS`：核心基线与复用路线成立，但存在明确、可追踪、经区分的非阻断缺口/修订建议；列出进入第11阶段的条件。
- `BLOCKED`：固定基线无法确认、关键数据库/权限/生命周期假设未核实、设计存在实质冲突、发现凭证风险或工作区保护失败。停止后续操作，列明解决条件。

不得自动宣布第10.2阶段已批准或进入第11阶段。任务完成后仅输出实际交付路径、核验矩阵、问题与建议、总体状态，停止并等待用户评审。
