---
title: 第11.3阶段专项技术验证执行任务书
type: codex-task
topic: 企业智能流水分析与现金流尽调
status: ready-for-execution
created: '2026-12-10'
version: '1.0'
phase: '11.3'
tags: [DataAgent, SpringAI, 技术选型, 专项验证]
---

# 第11.3阶段专项技术验证执行任务书 V1.0

> 11.2 评审方向已经用户确认。C 为正式产品优先验证候选，不是已经选定的生产技术栈。任务目标是取得真实 DataAgent 迁移可行性、迁移/运行权限、持久化、构建及供应链证据；不提前开发业务功能。11.4 才固化实际通过的版本。本任务发送给本地 Codex 执行后，按下述范围允许隔离实验操作；未明确允许的操作不得自行扩张。

## 1. 固定输入与启动条件

| 输入 | 固定值/位置 |
|---|---|
| 正式工程 | `D:/workspace/self_study/Gorson-DataAgent`（WSL `/mnt/d/workspace/self_study/Gorson-DataAgent`） |
| 分支与验收提交 | `dev` / `e7ffa0ab2851cfa273dca4e65de5769f2cc066af` |
| 上游、源码核验基线 | `27e7baa85db868a7364a977031f8f705d5988f1c` / `68494f10e59d6169167e564568b122fc24156079` |
| POC 固定参考 | `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`；实现提交 `4b72626f9de6e806c0dcd732a5f8387b72dafa95` |
| V2.1 正式设计 | `docs/06.upstream/phase10.2.1/`，包括 ADR、Phase11-Inputs、TD 登记册、DB、Architecture、Version-Task、schema-model.json 与 01/02/03/04 SQL |
| 11.1 盘点 | `evidence/Phase11/11.1/` 四份主要报告及 logs/01–11；原 CONDITIONAL_PASS 不覆盖 |
| 11.2 已批准方向 | `docs/07.detailed-design/phase11/Gorson-DataAgent-Phase11.2-Technology-Selection-Review-V1.0.md`，尤其 §2 C01–C11、§3 A/B/C/D、§4 D1–D10、§6 V11-01–08 |
| 历史证据 | `evidence/` 原始记录本地保留；POC 标签仅作为对照；不可随意发布 |

启动前读取上述文档及任务书，确认本地 HEAD、Tag 和源代码；11.1/11.2/11.3 文档可能未提交或已暂存，不要求工作树为空，不得替用户清理。若 HEAD 与固定提交不一致，记录差异，只有明确确认无业务/依赖差异且本轮验证仍取固定 commit 时才可继续；其他情况停止并报告。若任一必要输入缺失，记录具体路径与受影响任务，不从历史会话猜测内容。

## 2. 候选方案与实施顺序

| 方案 | Boot / Spring AI / Alibaba | JDK | 用途 |
|---|---|---|---|
| A | 3.4.8 / 1.1.2 / 1.1.2.2 | 21运行、17编译 | 原版正式源码及冻结 POC 的复现对照，不能成为默认生产版本 |
| C | 4.1.3 / 2.0.3 / 2.0.3.0 | 21编译及运行 | 优先验证候选；在实际依赖与构建中确认所有坐标，禁止仅改三个版本号宣称完成 |
| B | 3.5.16 / 1.1.2 / 1.1.2.2 | 21编译及运行 | C 不可行时的有限过渡备选；非生产终点，先提出评审请求，不自行展开全量 B 迁移 |
| D | 4.2.0 / 2.1.0 / 2.1.0.1 | 21 | 不在本任务执行范围 |

共同候选：MySQL 8.4 LTS、Flyway SQL 迁移、V0.1 45 张 fin 表、ES 8.19.x、MyBatis、Node 24 LTS/pnpm 11.9.0、现有 Nuxt 锁文件。MySQL/ES/Flyway 等精确补丁按可用正式发行、官方支持及实际 BOM 选择，记录原因和摘要；不使用浮动 latest 作为验收版本。A 仍使用原声明；不得用 C 的结果替代 A。B/D 未执行记 NOT_EXECUTED。

执行顺序：V11-01 → V11-02（A 控制组、C 迁移门禁）→ V11-03/04/05（数据库、权限、持久化）→ V11-06/07（向量、前端）→ V11-08（供应链）→ 关闭快照与汇总。C 编译、真实装配或核心 Graph 契约失败时，不把 A 或微型 demo 的结果冒充 C；依赖 C 的任务标记 BLOCKED_BY_V11_02，仍可完成不依赖 C 的 DDL 语法/独立前端/供应链取证，注明适用范围。无需用户在每一项成功时确认；若涉及方案 B、扩大范围、生产凭证、正式工程写入，必须停止该操作并等待裁决。

## 3. 隔离边界、允许操作与停止条件（V11-01）

### 3.1 允许的实验环境

- 优先 WSL2 后端：显式 JDK21 和 `/mnt/d/apache-maven-3.9.15/bin/mvn`；Windows 前端显式 Node24、pnpm11.9.0。不得改系统 PATH、注册表、全局 Maven/npm 配置。Wrapper 3.9.12 与 3.9.15 的差异单列；在隔离副本验证目标 Wrapper，实际 `mvn -v`/`java -version` 为准。
- 在正式工程之外创建唯一实验根目录，例如 `D:/workspace/self_study/Gorson-DataAgent-phase11-lab/<RUN_ID>/`；不同 A/C/POC/前端副本、Maven repo、pnpm store、配置、测试数据、日志各自明确。先确认空目录与磁盘容量。使用 `git archive <固定SHA>` 或等价只读导出，不使用 `git worktree add`，不把原 `.git`、工作树未提交文件、真实凭证复制到实验目录。必要输入 SQL/测试 fixture 单独只读复制并验证 SHA256。
- Maven 优先复制/复用已有缓存的**独立副本**（不得硬链接原缓存，不得把新依赖写回原仓库）；实际 settings 来源 `settings-gorson.xml`、`D:/maven_repository_gorson` 仅作定位，实验 settings 去除凭证与公司私服，使用隔离 repo 路径和可信公共源。先离线；缺失时允许公开依赖、官方镜像、公开漏洞数据库的必要下载，记录源、版本和网络失败；禁止使用不可信镜像/关闭 TLS、忽略校验和、上传项目或证据。无外网时记 NOT_VERIFIED，不反复无限重试。
- 允许在实验目录修改 POM、配置、兼容性适配、迁移脚本与最小验证代码；允许 Maven/前端构建和测试、隔离数据库 DDL/DML、创建专属容器/网络/卷。禁止在正式工程或冻结 POC 工程中写入这些改动。正式业务实现、模型重构、接口功能扩展均不在本次范围。
- 容器统一 `gda-p11-<RUN_ID>-*` 或等价唯一名称及 run 标签。新建 MySQL8.4/ES8.19 专用卷、网络；端口只绑定 `127.0.0.1`（例如 MySQL 13306、ES 19200、后端 18065、前端 13000；先确认无冲突再分配并记录），不要挂原数据库卷、不要连接真实数据库。现有 mysql8、es717、spring-ai-redis 等全部不得启停、升级、改配置、改数据；不得执行 Docker 全局 prune、down -v 作用于其他项目。禁止给应用挂宿主 Docker socket。若测试自动启动 Testcontainers，先审阅配置、核验只使用实验资源/随机映射端口，不依赖既有容器，不可保证则单列未执行。
- 使用本次生成的合成租户、合成流水、假凭证及本地 mock Chat/Embedding（固定向量、确定性计划/报告文本）；默认禁用外部模型调用、遥测和 MCP/代码沙箱对外入口。禁止读取真实流水、使用已有模型 key、发起付费调用或把数据发送到外部。网络下载工具与运行应用隔离，外部模型真实 E2E 不在本轮授权。

### 3.2 前置快照（任何实验写入之前完成）

1. 在正式工程和独立 POC 工程（存在时）记录分支、HEAD、Tag、`git status --porcelain=v1 -z`、`git ls-files -s -z`；对 raw 输出取 SHA256，记录 staged diff、unstaged diff 的哈希，不输出秘密内容。使用 `GIT_OPTIONAL_LOCKS=0` 执行只读 Git 检查，禁止 add/commit/push/merge/reset/checkout/stash 等写操作。
2. 对正式工程源码、配置、全部 docs（包括参考资料、未跟踪任务书）、历史 evidence（包括 ignored 日志、原报告、原 ZIP）与 POC 工程相应输入递归采集 `relative_path\tsize\tsha256`，按路径稳定排序；只排除本次唯一输出目录及明确列举的可再生构建缓存，排除理由、实际文件计数和总字节数需记录。若文件不能读或已有输出目录非空，停止或新建独立 RUN_ID，不覆盖历史证据。快照先于构建、复制和下载。修复 11.1 C01（历史 evidence 未实际纳入保护集）的问题；不能补造之前的快照。
3. 记录当前 Docker 容器/卷/网络/镜像 ID 与端口映射、实际工具链和实验目录解析后的绝对路径；核对不是正式工程子目录。验证原始设计 SQL、schema-model、lockfile、POC fixtures 的指纹；后续逐项核对。
4. 创建 `evidence/Phase11/11.3/`（若已有文件则使用子目录 `runs/<RUN_ID>/`）；原始详细日志可能含路径或秘密，仅本地保存，回传压缩包必须脱敏，不复制真实 settings、token、密码或运行环境全量 dump。

### 3.3 变更限额及停止规则

C 以最小适配验证为目的。若发现需更换 Graph/Agent 框架、重写 Planner/Executor/Report/SSE、改变数据库/接口契约，或预计生产源码改动超过 20 文件或 500 行（增删合计，统计不含测试/实验脚本，属于本轮预算阈值，不是架构质量指标），停止扩大改动，输出迁移断点、影响范围及 B/独立迁移立项建议。POM/配置与测试改动单独统计。不能删测试、排除核心模块、全局关闭校验、吞异常或简化功能来制造 PASS；若仅 compile 通过，不等于 verify 或运行通过。所有失败尝试保留，报告命令、退出码、环境及可复现的根因。

发生原工程/POC/现有容器非预期修改、误连真实库、秘密泄露风险或目标来源不可信，立即停止并记录，不擅自回滚他人工作；最后仍执行保护复核。可停止自建实验容器（仅按本次精确 ID），保留实验卷及日志便于复核；不得清理其他资源。新增实验资源、磁盘占用和清理建议写入报告。

## 4. V11-02：真实 DataAgent 平台迁移验证（P0）

### 4.1 A 控制组与冻结 POC

- 固定 dev 导出 A；用 11.1 已验证的 WSL JDK21/Maven3.9.15、原 POM 17 编译目标、独立 repo，取得实际 effective POM/依赖树与依赖校验和。对照 482 构件/90冲突标记（本次数量可变，必须解释坐标和 scope 口径）。先 `compile`，再执行不访问外部服务的代表性原测试；可安全运行的完整 `verify` 才执行，记录 Surefire/Failsafe、跳过原因、静态检查结果，不把 `-DskipTests` 当验收。冻结 POC 另行导出，用其原有六指标 fixture 做最小对照测试；若不可复现，仅保留 S5 历史1814为历史值，不宣称新验收通过。
- 原 POC fixture T001–T005 的 M001/M002/M011/M012/M013/M028 分别为 1,500,000 / 400,000 / 1,000,000 / 400,000 / 600,000 / 500,000（先以冻结 fixture 的 expected.json 复核）；与正式 AC07 大样本不同，禁止混淆。不得把 POC 32文件直接合并至 dev，也不把新 POC 测试数量与历史 S5 混用。

### 4.2 C 候选迁移

- 从固定 dev 单独导出 C。记录官方矩阵、发布坐标、父 POM BOM 顺序和实际 effective POM；核对 Boot4.1.3 / AI2.0.3 / Alibaba2.0.3.0 的 Graph、模型 starter、JDBC memory、MyBatis、WebFlux/Security、Jackson、MCP、Netty、ES 及测试插件。确认 JDK 编译 release21（读取最终插件配置及 class major 65）和运行21，Wrapper 目标版本须实测。不能假设旧 `graph-core` 坐标在2.x保持不变；定位实际目标制品、包名、API、JAR 与 SHA256，记清来源。分析原项目显式 pin 与目标 BOM 冲突，优先目标兼容矩阵，不随意强制单个传递 jar；保留每轮依赖树。
- 逐步完成依赖解析 → main/test compile → 安全的原有测试 → 实际应用装配与上下文烟测 → 工作流接口回归。运行配置仅实验库/合成数据/本地 mock，外部模型、MCP、沙箱关闭；真实 Graph/Planner/PlanExecutor/ReportGenerator/SSE 路径必须运行，不允许只写一个全新 demo 证明平台兼容。若需要 mock，限制在 LLM/Embedding 或明确外部适配边界，不能替换被验证的核心 Graph 或数据库持久化实现。
- 比较目标 Graph 注册/节点边与 A 的既有16/37、POC17/39；正式 dev 保持原 Graph，金融节点集成仅在 POC 参考/必要的实验探针中验证扩展契约，不要求正式业务已实现。验证状态键、工具回调、结构化计划、失败传播、SSE完成/取消/重连语义。用相同合成输入对照一条普通 SQL 路径、一个受控金融节点扩展或冻结 POC 测试路径；若 C 上仅能编译未能运行该扩展，单列风险，不可宣称金融 POC 完整迁移。

| 子项 | 通过证据 |
|---|---|
| P02-A | A 真实源码版本、实际编译/测试结果、差异与失败；原 POC 参考可追溯 |
| P02-C1 | C 有效依赖树与版本、JAR 哈希、Java21 编译目标、变更清单；无未解释的关键链接冲突 |
| P02-C2 | 真实 DataAgent 编译、核心测试和应用启动，非 mock 核心组件；明确哪些测试未跑 |
| P02-C3 | Graph/Planner/Executor/Report/SSE 关键路径对照及扩展契约烟测；缺口记 PARTIAL/FAIL |
| P02-C4 | MCP/沙箱默认关闭时不可经已知入口调用，且保留实际 runtime classpath 风险分析（不视为正式鉴权验收） |

若 C 不可达或超限，输出 `platform-migration-assessment.md`：首个失败、API/坐标断点、影响的类与测试、是否可小改修复、预计改动范围、后续建议；不得直接采用 B 或升级 D。V11-02 P0 未通过时不允许 11.4 将 C 锁成正式版本。

## 5. V11-03：MySQL8.4 + Flyway 分期迁移（P0）

- 创建专用 MySQL8.4 LTS 实例，记录实际 `SELECT VERSION()`、镜像 tag/digest、sql_mode、字符集/排序、时区、lower_case_table_names。核对 Flyway core/mysql 支持模块实际版本一致、驱动与 BOM、MySQL8.4 实测、使用版本/edition及许可。Flyway 运行进程与在线应用分开。不要假定官方通用支持即证明具体组合可运行。
- 从 `schema-model.json` 的 version 字段精确拆出 V0.1 45 表、V0.2 6 表；从 `01-schema-candidate.sql` 提取完整 CREATE TABLE 语句与必要前导设置（使用可靠解析/逐表比对，不用不安全的行切割），保留列、PK/UK/索引/CHECK 完整，验证原 SQL 与生成 SQL 的结构等价。51 表原件、02 演示种子、03/04 审计 SQL 不修改。上游 13 表/145列/10FK（全部 DELETE CASCADE，1个 UPDATE）从固定源码导出；禁用重复应用初始化。目标运行表必须来自**C实际JAR**或独立A对照（明确版本），严禁用1.x DDL冒充2.x。
- 实验迁移分四类：上游管理、依赖运行对象、V0.1金融、V0.2增量；采用独立版本化脚本（示例 V1__upstream、V2__runtime、V3__financial_v01、V4__financial_v02，具体编号由实验记录，非正式命名决定）。配置数据只允许合成测试夹具，原 `02` METRIC/DQ/RISK DRAFT/disabled 演示种子不直接作为生产迁移。`flyway_schema_history` 单列，Flyway clean 禁用，迁移不通过应用账号执行。

| 用例 | 断言 |
|---|---|
| DB01 空库 → V0.1 | 45 fin 表（6张 V0.2 不存在）；上游13表和目标实际运行对象；若保持1.x三表则业务/运行对象61，history另计。实际 `SHOW CREATE TABLE` 与候选结构及 FK/索引/CHECK/大小写一致 |
| DB02 重复迁移/validate | 第二次 migrate 无待执行版本，结构/行数不变；validate 成功；修改副本已执行脚本 checksum 后 validate 必须失败，不修改正式已应用脚本 |
| DB03 逻辑对账 | 执行 04 全120块（118引用 + 2实体空值检查）；空库只是语法烟测；加入合法合成记录与故意孤儿/非法实体引用（自研无FK），断言准确命中预期块；修复后全零。仅实验事务/库 |
| DB04 约束语义 | 同一D/S中交易重复版本被PK/UK拒绝，不同D/S允许；原S不变；fin_task未绑定双NULL可重复、单NULL违反CHECK、重复已绑定线程拒绝、业务幂等键重复拒绝；V0.1实体引用为空的应用/审计不变量；数据库不强制项不得假称DB约束 |
| DB05 V0.1 → V0.2 | 6张增表与现有数据/键保持；51 fin 表/521列/138逻辑引用/0物理FK；执行 03 全138块，校验合法与故障夹具；保持旧版本S不可变。运行对象仍按实际版本计数 |
| DB06 失败与恢复 | 仅在独立废弃实验 schema 上制造中途失败（MySQL DDL不假定事务回滚）；记录history与部分落地对象，使用实验备份恢复/重建及经核对的repair流程（不自动repair正式库），再次迁移验证一致 |

输出候选迁移 SQL/生成脚本、逐表比对清单、Flyway实际命令/退出码、metadata查询与断言、SQL校验和；记录受限权限下可否获得必要元数据。未执行 45→51 或 CHECK 负例不得仅凭计数判 PASS。

## 6. V11-04：迁移账号与运行最小权限（P0）

- 只在实验 schema 创建三类合成账号：迁移（需要实际 CREATE/INDEX/ALTER 等，按迁移脚本最小授权）、应用运行（必要表的 SELECT/INSERT/UPDATE/DELETE，按操作实测）、V0.2投影只读（仅授权实验投影对象，不访问主金融库）。管理建账号与授权由单独实验管理账号执行，不授予应用全局特权、GRANT OPTION 或 DDL 权限；权限测试日志不含密码。
- A参考 `MysqlSaver` 的 `CREATE_NONE` 与 `spring.ai.chat.memory.repository.jdbc.initialize-schema=never`，C以目标实际API、配置metadata与字节码为准。验证完整应用在迁移后使用非DDL账号启动及运行，必要时调整实验装配而不是加DDL权限。检查运行时实际 SQL/数据库审计（脱敏），不能只以配置键存在判定关闭成功。预先建表/索引结构错误时不允许静默跳过。
- 用运行账号对专用探针执行 CREATE/ALTER/DROP/CREATE INDEX/GRANT 拒绝负例，验证正常DML成功；不对真实对象操作破坏性DDL。投影账号验证 SELECT 授权投影成功、主库查询/DML/DDL拒绝。单独缺表 schema/错误DDL时，应用启动或 readiness 明确失败且不自动补建，不将未准备好视为正常服务。
- 原始上游安全配置目前并未实现正式产品授权。验证禁用通用 MCP/代码执行入口及新增实验授权门禁的可行性，不宣称正式 TD-017/TD-018 已关闭；D3混合认证、D4凭证加密详细设计移交15/16阶段，不实现全套 IAM 或 KMS。

通过条件：真实依赖与应用启动/必要读写均在非DDL运行账号下工作；自动DDL实际关闭；授权负例有明确断言。若依赖强制DDL，记录具体类/方法、实际错误，提出支持的替代 saver/初始化方案，不给运行账号临时全权后报PASS。

## 7. V11-05：Graph、ChatMemory 持久化与恢复（P0）

### 7.1 实际依赖和映射

对 A/C 分别定位目标 JAR、版本、SHA256、资源 DDL/反编译证据、实际 `SHOW CREATE TABLE`、索引、FK、初始化选项。A 的 GRAPH_THREAD/GRAPH_CHECKPOINT 与 JDBC memory 三表已由11.1静态定位，C 不预设同名同结构。记录 thread_name、物理 thread_id、checkpoint_id、RunnableConfig/请求 threadId 的真实映射及调用链。旧A中 `UNIQUE(thread_name,is_released)` 和时间排序问题按 C02–C04 验证。第三方表不直接加 tenant/project 列；不以全局UUID难猜代替授权。

| 用例 | 操作与断言 |
|---|---|
| G01 | 合成 C/task 与 namespace 绑定，创建线程、存取checkpoint，核对逻辑与物理ID、node/state/next node，不把 checkpoint 当业务真相 |
| G02 | 实验授权封装校验 tenant/project/analysis/conversation/task；租户B持有租户A的真实逻辑ID，访问、恢复、反馈、取消均拒绝；同租户不同项目同样拒绝；未绑定或撤销状态拒绝。仅证明实验封装路径，不是所有上游入口已安全 |
| G03 | pause → 停止应用进程 → 使用同一专属库重新启动 → 恢复 → 完成；核对 checkpoint 与状态序列、重复反馈拒绝/一次生效。明确恢复前后进程ID及数据指纹，不用内存对象模拟重启 |
| G04 | 对1.x对照实际验证同名创建/释放/再次创建/再次释放，记录 UNIQUE 约束冲突或实际行为；目标方案采用服务端生成、永不复用的逻辑线程ID，再验证两个独立线程释放正常。目标API有变化则按实际映射重跑 |
| G05 | 并发恢复/反馈或同一 conversation 的非终态任务争用，实验 CAS/锁/feedback epoch 只有一个有效推进；单实例结果不能外推多实例TD-006；无正式实现时仅报告探针结论 |
| M01 | JDBC memory 写入、读取、窗口保存和删除；相同秒内多条消息反复读取与重启比较顺序；验证实际 timestamp 精度、排序键，不能凭某一次稳定排序断言确定性 |
| M02 | 同 conversation 并行 saveAll/读取，构造确定性屏障观察覆盖/丢失或一致性；不同 conversation 隔离；事务回滚验证；以目标API实际行为为准 |
| M03 | 重启后读取、删除/撤销后的上下文处理；与上游 chat_session/chat_message 以及 fin_message 证据引用职责区分，memory 不作审计或版本事实源 |

若依赖的同秒排序、并发保存、同名复用等原生局限确实复现，应标注 REPRODUCED_RISK 而非假 PASS；验证可实施约束（不复用ID、单C串行、独立业务事实记录等）及残余风险。关键恢复/权限无法满足则 P0 条件不通过。目标C的实验性隔离封装不得声称关闭TD-001/009/016。

## 8. V11-06：向量存储与版本兼容（P1）

- 现有 ES7.17.20 不改动。新建独立 ES8.19.x，精确选择服务端和目标客户端同受支持版本线，记录镜像digest、Java client 实际解析版本、JSON provider/连接配置、官方兼容政策。若 C BOM 解析出9.x client或不兼容组合，明确记录并评估目标支持组合，不强行覆盖单个依赖。不得假设8.18 client兼容7.17。
- 使用实际目标 Spring AI VectorStore 与 DataAgent schema检索适配路径，固定本地 mock embedding（实际维度记录），合成两个 tenant/project 的文档和向量；验证索引 mapping/dimension/similarity、写入、同义查询 topK、metadata过滤、更新/删除、跨租户排除、错误维度负例、重启后检索仍成功、租户级清理不影响另一租户。若仅做原生 ES 客户端 CRUD，记录 PARTIAL，不冒充 DataAgent 集成通过。
- A 的 SimpleVectorStore 是控制组，内存重启丢失记录为已知限制；不得引入 Redis、Kafka、Nacos 作为补救。ES 不可行时提出 Milvus/重建策略比较，不自行搭第二套正式向量存储。ES 客户端与服务端支持情况、实际客户端能力、性能烟测与正式 SLA 分开；不做10万流水业务性能验收。

## 9. V11-07：前端生产构建与传输烟测（P1）

- 独立 Windows 副本，记录实际 Node24/pnpm11.9.0 路径、`package.json` 与 lockfile hash、pnpm store 独立位置、registry来源。执行 `pnpm install --frozen-lockfile`（先尝试离线缓存，必要时可信公共 registry）；审查 lifecycle scripts，允许项目现有必要构建脚本；失败记录根因，不能 `--no-frozen-lockfile` 或修改正式锁文件作为成功条件。
- 执行 `pnpm test:unit`、`pnpm build`，记录退出码、真实测试统计和 `.output` 等产物实际路径、摘要、体积、构建警告。若需要临时 lock 修订作为兼容实验，另建副本、独立评审建议，不把修订后结果冒充原锁文件 frozen build。
- 用实验后端或受控本地 SSE mock（明确区别）启动生产 preview，验证页面静态资源、同源代理、SSE流式增量/完成/断线重连/取消、错误处理与 XSS 渲染基本负例；不得直接连接现有业务后端或真实模型。C未启动时只判前端独立构建及 mock 契约，真实端到端记 BLOCKED。无生产部署许可或 SLA 结论。

## 10. V11-08：版本复现、许可证、SBOM、漏洞与冲突（P0）

- 分别输出 A 与可解析 C 的 Maven SBOM、前端锁文件 SBOM（CycloneDX/SPDX，优先已有/可信官方工具，工具只安装至隔离目录）。记录工具/版本、扫描日期、数据源/数据库更新时间、范围（runtime/test/build/direct/transitive）、实际构件坐标、镜像 digest、输出校验和；SBOM 与依赖树/lockfile 对账，不能只列直接依赖。可用时审计镜像依赖及 OS 软件包。若工具/源不可达，保留清单及失败证据，标 NOT_VERIFIED，不伪造报告。
- 对许可证标识（含多许可、未知、NOTICE/再分发义务）逐项或按等价许可组核验来源并保留组件映射；区分 Maven runtime/test、npm runtime/dev 与容器镜像；未知许可单列。Apache-2.0 项目许可不等于第三方依赖全合规。评估 Flyway 所选 edition 实际能力和许可，不默认商业功能可免费生产使用。
- 解析冲突标记与实际有效版本，重点 MCP 0.14/0.17混用（A）、Netty 4.1.123/4.1.114 分裂（A）、Jackson、JSON Schema、JDBC、Elasticsearch、MCP target BOM 收敛，验证实际运行/linkage。不同 classifier/平台 native 包不自动认定版本冲突；遗漏/覆盖的坐标和原因、运行类路径可达性必须明确。不能只看 POM 属性。
- 生成漏洞结果（CVE/GHSA/严重度/版本/可达性/修复候选/缓解/例外/责任阶段），区分已知风险、误报、未知、可达未修复；不因开关关闭就断言依赖无风险。扫描失败或高危可达未处置，不允许生产版本锁定；11.4需人工确认例外或迁移决策。不要为了消除扫描警告擅自升级整个平台。
- 记录目标版本候选的官方维护周期及公告，使用版本矩阵及已实测制品证据；正式精确 JDK vendor/patch、Maven/Wrapper、BOM、直接依赖、前端锁、镜像摘要建议形成 target proposal，非11.4最终冻结。

## 11. 技术选型输入及门禁映射

| 决策 | 本轮证据 | 尚需后续确认 |
|---|---|---|
| D1 单模块 | V11-02 真实 DataAgent 兼容及 financial 扩展探针 | 13/14详细设计，不新增模块 |
| D2 Flyway | V11-03/04 真实迁移、权限、恢复、许可 | 11.4版本及命名固化 |
| D3 会话+API Key | V11-02/04/05 实验装配与关闭旁路；记录原始开放面 | 15/16鉴权、SSE、IdP和资源授权，TD-017仍OPEN |
| D4 凭证 | 仅实验合成凭证、日志脱敏与实际依赖路径 | 15/16秘密管理、轮换、迁移，TD-018仍OPEN |
| D5 Graph隔离 | V11-05实际映射、授权/恢复、同名释放 | 13/14正式绑定与全入口，TD-001/006/009仍OPEN |
| D6 ChatMemory | V11-03/04/05迁移、禁DDL、排序并发、恢复 | 11.4选型及后续实现，TD-016不能仅凭探针关闭 |
| D7 45/51 | V11-03两阶段迁移、118+2与138对账、约束负例 | 11.4固化、后续实现，TD-019仍OPEN |
| D8 最小权限 | V11-04运行/迁移/投影账号负例 | 16部署授权清单 |
| D9 Java21 | V11-02实际编译及运行、Wrapper | 11.4精确发行版/补丁锁定 |
| D10 POC回归 | V11-02/05对照、恢复；POC-10维持PARTIAL | 13–16同题SQL/正式功能及多轮回归，TD-012仍OPEN |

TD-001–TD-019 原门禁不变；重点 TD-008/013/015/016/017/018/019，附本轮证据和剩余缺口，不批量关闭。108功能（57/38/13）、V01–V19、正式 AC01–AC12 仍以 V2.1/功能规格为准。本任务是技术可行性，不是正式产品验收、真实银行数据或生产部署授权。

## 12. 交付物与机器可读约定

全部输出至 `evidence/Phase11/11.3/`（已有输出时 `runs/<RUN_ID>/`）。不修改11.1/11.2或历史 evidence。实验代码、生成SQL与可复现实验配置放在实验根目录，回传时只收集必要的脱敏差异/脚本；禁止将大型二进制、依赖缓存或真实凭证混入证据包。建议以下结构：

```text
evidence/Phase11/11.3/
  technical-validation-report.md
  platform-migration-assessment.md
  candidate-version-matrix.json
  verification-result.json
  protected-workspace-check.md
  logs/
    01-baseline/           # 原工程/POC前后清单、索引/状态指纹、容器清单
    02-platform/           # A/C effective POM/tree、JAR/编译/测试/应用烟测、变更清单
    03-migration/          # 生成SQL、Flyway/SHOW CREATE TABLE/对账及约束断言
    04-permissions/        # 授权清单、负例、启动日志
    05-persistence/        # JAR DDL/映射、恢复和并发断言
    06-vector/             # 实际客户端/服务端、向量断言
    07-frontend/           # frozen install、unit/build/preview、lock hash
    08-supply-chain/       # SBOM、license、漏洞、冲突、镜像digest
  experiments/            # 脱敏最小差异、测试夹具、迁移与复现脚本（按需）
```

每个实际执行用例记录 candidate、test_id、输入/断言、命令（秘密用占位符）、开始/结束时间、exit_code、实际结果、适用范围、证据相对路径及 SHA256。禁止把历史S5报告计入本次实测。JSON 使用真实字段，以下是结构示意（值为示例，不是已执行结果）：

```json
{
  "phase": "11.3",
  "run_id": "<RUN_ID>",
  "baseline": {"dev": "e7ffa0ab2851cfa273dca4e65de5769f2cc066af", "poc_tag": "poc-v1.0"},
  "overall_status": "NOT_EXECUTED",
  "checks": [{"id": "V11-02", "candidate": "C", "priority": "P0", "status": "NOT_EXECUTED", "cases": [], "evidence": [], "blockers": []}],
  "decisions": [],
  "technical_debts": [],
  "failed_attempts": [],
  "unverified": [],
  "protection": {},
  "artifacts": []
}
```

候选版本矩阵至少含 component、declared、resolved、runtime、POC observed、proposed target、candidate、scope、SHA/digest（适用时）、support/license/vulnerability status、evidence refs、decision status；目标建议不得标 FROZEN。`verification-result.json` 汇总 V11-01–08 全八项、子用例、实际未执行原因及交付文件 hash（自身不列入自哈希清单）。保护报告记录前后清单差异、HEAD/索引/状态及容器保护。两个 JSON 实际解析校验、hash全量复算；文档间统计一致。

## 13. 最终验收与停止点

| 状态 | 含义 |
|---|---|
| PASS | 实际执行、断言满足且证据完整，仅在对应版本和实验边界有效 |
| PARTIAL / CONDITIONAL_PASS | 已验证部分能力，明确例外、影响和责任；不替代关键实际验证 |
| FAIL | 执行但断言不满足；保留失败证据 |
| BLOCKED | 依赖任务失败或资源不可用，具体原因可追溯 |
| NOT_VERIFIED / NOT_EXECUTED | 无实际验证；区分未能验证与明确未执行 |
| REPRODUCED_RISK | 已复现原始风险，必须说明缓解是否实测，不能冒充能力通过 |

**P0门禁**：V11-01保护通过，V11-02真实C平台可行性、V11-03迁移、V11-04最小权限、V11-05关键恢复/隔离路径、V11-08实际依赖及风险可评审；如未通过，输出具体阻断和方案建议，禁止直接声明11.4已可锁定生产版本。P1未通过可报告范围与后续计划，不能标成已支持。任何前后保护差异未解释则整体FAIL。条件项只能由评审裁决接受，不由执行代理自行豁免。实验结束，复核全部历史 evidence（排除本次输出）、正式与POC工程、Git索引、原容器资源；确认实际候选版本及证据可追溯。停止在11.3，不修改正式 POM、SQL、架构设计或历史报告，不执行Git写入、不自动进入11.4/12。

## 14. 参考资料

- 本地11.1原始盘点及11.2评审为直接输入；已批准的方向与尚未锁定的版本严格区分。
- [Spring AI Alibaba 2.0.x 版本与依赖](https://www.java2ai.com/docs/2.0.x/versions/)；[2.0.x 新特性与迁移](https://www.java2ai.com/docs/2.0.x/release-highlights/)（2026-12-10核对，C候选矩阵，不证明DataAgent兼容）。
- [Elasticsearch Java Client 兼容政策](https://www.elastic.co/docs/reference/elasticsearch/clients/java)；[Flyway MySQL 支持与独立模块](https://documentation.red-gate.com/flyway/reference/database-driver-reference/mysql)。具体 patch/edition/支持范围及实测结果仍待本地核验。
