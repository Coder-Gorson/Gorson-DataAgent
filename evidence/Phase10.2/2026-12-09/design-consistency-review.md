# 第10.2阶段 设计输入一致性核验报告（T03）

- 阶段：10.2（正式架构基线核验）
- 日期：2026-12-09（Asia/Shanghai）
- 正式工作区：`D:/workspace/self_study/Gorson-DataAgent`，分支 `dev`，HEAD `68494f10e59d6169167e564568b122fc24156079`
- 固定 POC：tag `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`（annotated tag 对象 `0fd6ed512f77db4340782cd84032d2a13ff37dac`）
- 核验方式：只读。设计文档、SQL、JSON 与 `poc-v1.0` 源码逐一比对；未修改任何设计原件。
- 结论：**输入完整、可读，核心口径（51 表 / 4 调整 / 47 不变 / 138 引用 / 0 外键 / 16-37 与 17-39 拓扑）可复现**。共发现 17 项偏差：1 项高（D-02 上游 12/13 表）、5 项中（D-01、D-04、D-06、D-07、D-08）、11 项低；D-02（P0）建议第 11 阶段前修正，D-01 与其余随文档修订；无阻断项。

## 1. 输入完整性

| 输入 | 字节 | 用途 | 读取结论 |
|---|---:|---|---|
| `Gorson-DataAgent-System-Architecture-V2.0.md` | 49,244 | 总体架构、Graph 集成、部署与拟建模块 | 完整读取；§9.2 拓扑计数已复核 |
| `Gorson-DataAgent-Upstream-Integration-Baseline-V2.0.md` | 11,590 | 上游复用边界与运行表 | 完整读取；上游表清单有 1 处缺陷（D-02） |
| `Gorson-DataAgent-Data-Flow-Design-V2.0.md` | 4,727 | 端到端数据流 | 完整读取；与 Graph/SQL 节点一致 |
| `Gorson-DataAgent-Version-Task-Design-V2.0.md` | 11,005 | 版本、状态机、回归场景 | 完整读取；13 个回归场景与 AC07 金额可查 |
| `Gorson-DataAgent-Domain-Model-V2.0.md` | 7,667 | 领域对象、聚合、命令与事件 | 完整读取；内部自洽，未见与数据库表冲突 |
| `Gorson-DataAgent-Database-Design-V2.0.md` | 72,161 | 51 张候选表与 138 项逻辑引用 | 完整读取；4 张调整表列序有问题（D-04） |
| `Gorson-DataAgent-ADR-10-POC-Baseline.md` | 6,829 | POC 固化决策、证据账本、技术欠债 | 完整读取；POC 分支描述已过时（D-11） |
| `Gorson-DataAgent-POC-Freeze-Codex-Task.md` | 3,847 | 上一轮冻结任务基线 | 完整读取；沿用“12 管理表”错误口径（D-02） |
| `Gorson-DataAgent-Phase10.2-Codex-Task-V2.1.md` | 17,432 | 本阶段任务书 | 完整读取；11 项交付物与状态规则明确 |
| `schema-model.json` / `validation.json` / `sql/01..03` | 77,953 / 1,394 / 37,859+26,553+47,439 | 机器可读模型与 DDL | 三个来源一致；`validation.json` 的 `tables:107` 为文档表格数（D-16） |
| `diagrams/*.dot` | 19 个 | 架构/ER/DFD/状态图 | 存在且可读；文档引用的 `ER-V2.0.dot` 不存在（D-01） |

补充：`docs/02.product/Gorson-DataAgent-Functional-Specification-V1.0.md`（55,950 字节，108 项功能）为 Version-Task 的上游依据，存在且可读；PRD V1.0 亦存在。除 `evidence/Phase10.2/` 外，本阶段未写入任何设计目录。

## 2. 核验结论汇总

| 编号 | 核验项 | 文档口径 | 实测证据 | 结论 |
|---|---|---|---|---|
| C-01 | 候选表数量 | 51 | `schema-model.json` 顶层 51 键；`01-schema-candidate.sql` 51 次 `CREATE TABLE`；DB 文档 51 个 `### fin_*` 标题 | PASS |
| C-02 | 调整/不变表 | 4 调整、47 不变 | `validation.json:3-9`；4 表 DDL 与文档字段表逐列一致 | PASS |
| C-03 | 候选列总数 | 未明示总数 | JSON 51 表列数求和 = 521；与 SQL、文档字段表逐表相等 | PASS（补记 521） |
| C-04 | 逻辑引用 | 138 | JSON `logical_references` 合计 138；`03-logical-reference-audit.sql` 138 个 `relation_name`/`SELECT`/`FROM fin_*` | PASS |
| C-05 | 物理外键 | 0（51 张自研表） | JSON `fk` 全空；SQL 无 `FOREIGN KEY`/`REFERENCES`；上游 `schema.sql` 另有 10 个 FK（已由文档 `:50` 保留说明覆盖） | PASS（限定有效） |
| C-06 | 上游管理表 | 12 | `schema.sql` 实际 13 张（含 `agent_datasource_tables`） | **FAIL（D-02）** |
| C-07 | 上游物理外键 | 未列数 | `schema.sql` 10 个（agent/business_knowledge/semantic_model/agent_knowledge/datasource 相关等） | 需在 T04 清单补记（非矛盾） |
| C-08 | Graph 节点/展开边 | S3：16/37；S4-S5：17/39 | HEAD 源码 `addNode=16`、`addEdge=6`、11 个 dispatch、31 个条件目标 → 37；POC `addNode=17`、`addEdge=7` → 39 | PASS（计数口径已复核） |
| C-09 | 查询流事件 | 445 | `evidence/S2/S2-baseline.md:15`：445 个事件，第 444 个 `RESULT_SET`，最后 `complete` | PASS |
| C-10 | 自动化测试 | 1814/0/0/0 | `evidence/S5/S5-test-results.md`；ADR-10:31；System-Architecture:273 | PASS |
| C-11 | 功能版本分布 | 108（57/38/13） | Functional-Specification:54-56 版本表：V0.1 P0=57、V0.2 P0=38、V0.3 P1=13 | PASS |
| C-12 | 回归场景 | V01–V13 | Version-Task:146-162 完整 13 条 | PASS |
| C-13 | AC07 模拟金额 | M001/M002/M003 不变；M011/M013/M028 换版变化 | Version-Task:164 与 S5 六指标结果一致 | PASS |
| C-14 | 领域模型 | 8 域 / 28 对象 / 13 值对象 / 12 命令 / 5 事件 | Domain-Model 内部一致；`fin_query_projection` 无领域对象 | PASS（有 1 项缺口说明） |
| C-15 | ADR 证据账本 | POC-01..12，GO（有条件） | ADR-10:19、39-50；与 S5 报告一致 | PASS（含 D-11/D-15 注记） |
| C-16 | ER 图纸引用 | `ER-V2.0.dot` | 实际 `ER-00.dot`–`ER-07.dot`，无 `ER-V2.0.dot` | **FAIL（D-01）** |
| C-17 | README 索引 | 8 份设计 | README:23-30 未收录 V2.1 任务书 | PARTIAL（D-10） |
| C-18 | 调整表列序 | 无明显约定 | 4 表 `created_at` 均不在最后一列，与 47 表惯例相反 | 需修正（D-04） |
| C-19 | 构建环境 | S5：JDK 21 + Maven 3.9.15 | `pom.xml:31` `java.version=17`；wrapper 固定 3.9.12 | PARTIAL（D-13，非设计矛盾） |

## 3. 详细核验

### 3.1 数据库口径（C-01–C-05、C-18）

- **51 表三源一致**：`schema-model.json` 顶层键、`01-schema-candidate.sql` 的 51 个 `CREATE TABLE`、DB 文档 §3 的 51 行清单及 51 个 `### fin_*` 标题完全同集合；域分布求和 6+1+8+1+3+3+9+5+2+3+4+5+1 = 51。
- **4 张调整表**：`fin_conversation`、`fin_message`、`fin_task`、`fin_query_projection` 的字段与 `01` 一致；其余 47 表结构与 V1.1 相同（DB 文档 `:17`）。4 表均使用 `(tenant_id, project_id, ...)` 复合主键，其中 3 张为复合 PK，`fin_query_projection` 亦为复合键；候选包中唯一单列 PK 为 `fin_tenant`。
- **138 项引用**：计数口径为“子表→目标表”的引用点，复合键整体计 1；含自引用；可空键为 NULL 时跳过；跨 schema 的上游引用不计入（DB 文档 `:172` 明确要求独立对账）。该口径已在 `03` 的 138 个查询块与 JSON 之间逐项对齐，未发现多算/漏算。
- **0 物理外键**：仅对 51 张 `fin_*` 成立（DB 文档 `:23`），上游既有 FK 与级联在 `:50` 明确保留为候选策略；上游 `schema.sql` 实测 10 个 FK，其中 `chat_session`/`chat_message` 各 1 个 `ON DELETE CASCADE`。该限定语位置靠后，阅读摘要时容易误读为“全库 0 外键”（D-03）。
- **列序问题（D-04）**：47 表惯例为 `created_at` 最后一列；4 张调整表例外——`fin_task` 的 `created_at` 后仍有 4 列（`01:680-684`），`fin_conversation` 后 5 列（`:735-740`），`fin_message` 后 2 列（`:760-762`），`fin_query_projection` 后 3 列（`:799-802`）。文档与 SQL 一致地保留了该列序，说明不是笔误而是设计遗漏；未见迁移/版本说明。

### 3.2 上游集成与运行表（C-06、C-07）

- **12 vs 13（D-02）**：DB 文档、S3 复用矩阵、POC 冻结任务均写“12 张管理表”；`schema.sql` 实际 13 张，漏掉 `agent_datasource_tables`（agent 与 datasource 的多对多授权表，含 `agent_datasource_id`+`table_name` 唯一键）。该表虽无独立 Entity，但由 `AgentDatasourceTablesMapper` 注解 SQL 读写，属上游真实表。影响：第 11 阶段迁移/授权范围、T04 清单、T07 输入均需按 13 表计算；若不修正，Phase 11 会漏迁该表。
- **运行表**：`GRAPH_THREAD`/`GRAPH_CHECKPOINT` 由 `graph-core 1.1.2.2` 的 `MysqlSaver.initTables()` 创建，DDL 与唯一索引见字节码证据（`evidence/S3/mysql-saver-bytecode.txt:830-838`）；JDBC ChatMemory 表由 `spring.ai.chat.memory.repository.jdbc.initialize-schema: always` 创建（`application.yml:28-33`），本地无 DDL 来源。运行表合计至少 3 张（2 张 Graph + 1 张 ChatMemory），且 Graph 表无 tenant/project 列，这是 TD-001/TD-002 的直接来源。
- **上游外键**：10 个物理 FK 中含 2 个 `ON DELETE CASCADE`（session→agent、message→session），3 个 `ON UPDATE/DELETE CASCADE`（`agent_datasource_tables`）；`logical_relation.datasource_id` 与 `user_prompt_config.agent_id` 无 FK。与 DB 文档“上游既有 FK 保留”一致，但文档未列出具体数量，T04 已补记。

### 3.3 图拓扑与运行证据（C-08–C-10）

- 静态源码（`poc-v1.0`）在 `DataAgentConfiguration.java:235-287` 实测：16 个 `addNode`、6 个 `addEdge`、11 个 `addConditionalEdges`，11 个 dispatcher 条件目标数合计 31，展开边 6+31=37；与 S3 报告“16 节点、37 展开边”一致。
- POC 增加 `FINANCIAL_METRIC_NODE` 后 `addNode=17`、`addEdge=7`，`PlanExecutorDispatcher` 新增 1 个条件目标，展开边 39；与 S4/S5 报告“17 节点、39 展开边”一致。System-Architecture:273 自注“计数口径需在固定源码上复核”，本次已复核通过，该项不再属于待验证项。
- 运行证据：S2 原版收支 SQL 产生 445 个查询流事件（第 444 个 `RESULT_SET`，最后 `complete`），与 ADR/S5 描述一致；S5 全量构建 1814 项测试通过（0 失败/错误/跳过），与 ADR-10:31 一致。

### 3.4 版本、功能与验收（C-11–C-13）

- Version-Task:169 引用 `Functional-Specification-V1.0-fixed`；仓库文件名为 `Gorson-DataAgent-Functional-Specification-V1.0.md`，内容为 F01–F12 共 108 项，版本表（`:54-56`）给出 57/38/13，与 Version-Task 的“108 项（57/38/13）”一致。命名中的 `-fixed` 无对应文件（D-14）。
- 13 个回归场景 V01–V13 覆盖换版、租约、幂等、撤权、迟到 SSE、checkpoint 未提交等，与 ADR-10 的 TD-002/TD-004/TD-012/TD-013 对应，未见场景与退出条件冲突。
- AC07 金额（M001 12,860,000；M002 8,350,000；M003 4,510,000 不变；M011 9,860,000→9,360,000；M013 2,560,000→2,060,000；M028 1,800,000→2,300,000）与 S5 六指标结果一致；M028 明确标注“V0.2 才正式交付”。

### 3.5 领域模型（C-14）

- Domain-Model 的 8 个限界上下文、8 个聚合、28 个领域对象、13 个值对象、12 条命令、5 个候选事件内部一致；`fin_conversation`/`fin_message` 仅作为上游会话/消息的绑定与引用（`:158` 与 DB 文档一致），不再保存标题/角色/正文。
- 缺口：`fin_query_projection` 在领域模型中无对应对象（投影被视为物理实现，非领域概念），可接受但应在 Phase 11 的读模型说明中显式标注；`DRAFT/IN_REVIEW/...` 等状态映射与 Version-Task 一致。

### 3.6 ADR 与证据账本（C-15）

- ADR-10:19 决策为 GO（有条件），:33 生产就绪为“否”，:35 明确本阶段未访问本地 Git；:29-31 的补丁 SHA、1814 构建与本次核验一致（补丁哈希见 `patch-verification.json`）。
- 证据账本 POC-01..12 与 S5 报告一致：POC-10 为 PARTIAL（S5 普通 SQL 同题回归日志缺失），POC-12 为 PARTIAL（多轮/多实例/真实取消未充分验证）。需注意 `:31`“S5 原日志已核对”指 1814 构建日志，`:42`“S5 同题日志未随包提供”指普通 SQL 同题回归日志，两者不是同一文件（D-15）。
- 过时项：`:28`“POC 分支 HEAD 仍为官方 SHA、尚未提交”已被本轮核验推翻（HEAD=`8093bd6`），属评审前状态描述，应在评审稿中更新（D-11）。

### 3.7 文档索引与图纸（C-16、C-17）

- README:23-30 列出 8 份设计文档与 POC 冻结任务，但未收录 `Gorson-DataAgent-Phase10.2-Codex-Task-V2.1.md`；索引不完整，不影响内容，但会降低评审可发现性（D-10）。
- DB 文档 `:52-100` 引用 `ER-V2.0.dot` 及带 `Gorson-DataAgent-` 前缀的图名；`diagrams/` 实际为 `ER-00.dot`–`ER-07.dot`（8 张），无 `ER-V2.0.dot`；其余 `AR-01/02`、`DFD-00..02`、`DM-01/02`、`ST-01..04` 共 11 张，合计 19 张 DOT，与 `validation.json` 的 `diagrams:19` 一致。图纸链接失效（D-01），建议修正文档链接或在 `diagrams/` 增加聚合 `ER-V2.0.dot`。

## 4. 不一致清单（按优先级）

| ID | 级别 | 位置 | 差异 | 影响 | 建议 |
|---|---|---|---|---|---|
| D-01 | 中 | DB 文档 §3 图引用（`:52-100`） | 引用 `ER-V2.0.dot`，实际为 `ER-00..07.dot`，且文档图名多前缀 | 评审者无法按链接打开 ER 图 | 修正为 8 张分图或补聚合图；保留 `validation.json diagrams:19` 口径 |
| D-02 | 高 | DB 文档、S3 复用矩阵、POC 冻结任务 `:49`、README | 上游管理表写 12，实际 13（漏 `agent_datasource_tables`） | Phase 11 迁移/授权范围漏 1 表；T04/T07 数字需按 13 | 改为 13 并补该表用途/键 |
| D-03 | 低 | DB 文档 `:23` vs `:50` | “0 物理外键”限定语在 51 张自研表，摘要处易误读为全库 | 可能被误读为上游也无 FK | 在摘要首句加“仅 51 张 fin_* 自研表” |
| D-04 | 中 | 4 调整表 DDL（`01:680-684/735-740/760-762/799-802`） | `created_at` 不在最后一列，与 47 表惯例相反；无迁移说明 | 代码生成/ORM 字段顺序假设可能出错；评审需逐表确认 | 统一列序或注明例外原因与迁移方式 |
| D-05 | 低 | `01:743`、DB 文档 `:1332` | `fin_conversation` UK `(tenant,project_id,analysis_id,id)` 含 PK 列，冗余 | 无功能影响，增加索引维护成本 | 删除该 UK 或改为逻辑唯一约束说明 |
| D-06 | 中 | `01:410-411`、`01:474-475` | `fin_draft_member`/`fin_snapshot_member` 的 PK 已唯一，UK 再加 `record_version` 与 PK 矛盾 | “同交易多版本”语义与 PK 冲突，可能导致写入失败或版本覆盖 | 明确是否允许同交易多版本；若允许，PK 应含 `record_version` |
| D-07 | 中 | `01:687`、`01:697`、DB 文档 `:168` | `fin_task` UK `(graph_namespace,graph_thread_ref)` 含可空列，MySQL 下多 NULL 不冲突 | 未绑定 Graph 的任务不受唯一约束，可能重复建任务 | 用生成列/哨兵值或应用层唯一约束 |
| D-08 | 中 | `02:4-73`、`01:82` | `fin_config_version` 只播 METRIC/DQ/RISK，`config_type` 无 CHECK；DICT/TEMPLATE/REPORT 无落点 | 字典/模板/报告版本无表可存，与“版本管理”承诺不符 | 补种子与 CHECK 枚举，或明确由其他表承担 |
| D-09 | 低 | DB 文档 `:17`/`:158` | 51 表含 6 张 V0.2，但未并列“V0.1 实际 45 张” | 版本范围易被误算为 51 | 并列 45/51 两个数字 |
| D-10 | 低 | README:23-30 | 未收录 V2.1 任务书 | 评审入口不完整 | 补一行索引 |
| D-11 | 低 | ADR-10:28、:35 | “POC HEAD 仍为官方 SHA/尚未提交”“未访问本地 Git”已被本轮核验推翻 | 评审稿陈述过时 | 更新为“Phase10.2 已核验，HEAD=8093bd6” |
| D-12 | 低 | S3 复用矩阵 `:27` | 同样写“12 CREATE TABLE” | 同 D-02 | 随 D-02 一并修正 |
| D-13 | 低 | `pom.xml:31`、wrapper 3.9.12 vs S5 环境 3.9.15/JDK21 | 构建环境记录与工程声明不完全一致（JDK 目标 17、实际 21 编译） | 不影响运行，但影响可复现性记录 | 在 T07 记录“以 wrapper 为准/实际使用 3.9.15”，或统一环境 |
| D-14 | 低 | Version-Task:169、DB 文档 `:24` | 引用 `...V1.0-fixed`，仓库无该文件名 | 溯源时多一次映射 | 统一为仓库实际文件名 |
| D-15 | 低 | ADR-10:31 vs :42 | “S5 原日志已核对”与“S5 同题日志未随包提供”并列，易被读成矛盾 | 评审可能误判证据完整性 | 注明“构建日志已核对；同题 SQL 回归日志缺失” |
| D-16 | 低 | `validation.json:24` | `docs.*.tables=107` 是 Markdown 表格数，与顶层 `tables=51` 同名字段并存 | 易误读为 107 张表 | 字段改名 `markdown_tables` 或在文档说明 |
| D-17 | 低 | S3 报告 vs S5 报告 | 16/37 与 17/39 并存，未在 S5 文档写明“POC 新增 1 节点/2 边” | 读者可能认为自相矛盾 | S5 文档注明差异来源（`FINANCIAL_METRIC_NODE`） |

## 5. 不可复核项（NOT_VERIFIED，不阻断）

1. `SPRING_AI_CHAT_MEMORY` 的实际 DDL：由 `graph-core`/Spring AI JDBC 依赖在运行时创建，本地无建表源码；只能确认 `initialize-schema: always` 会触发。
2. `graph-core 1.1.2.2` JAR 本体：本机 `~/.m2` 无该构件（`com/alibaba/cloud/ai` 为空），运行表 DDL 依据 POC 证据中的字节码反编译片段，非本地 JAR 直接核对。
3. S5 普通 SQL 同题回归的原始日志：随包缺失，仅 S5 报告自述；ADR 与 S5 均将其列为证据缺口。
4. 历史续跑任务 `schedule-4bbeecf0-b64d-4b8b-9297-d166a7746632`：本会话调度表返回 `schedule_not_found`，无法确认其 active 状态（本会话可见调度记录中没有该任务）。
5. 8 张 ER DOT 的渲染一致性：文件存在、链接可解析，但未逐张渲染比对；以 `diagrams:19` 计数与文档引用为准。
6. 设计文档中“AI 辅助生成”的字段/索引命名是否全部符合 MySQL 8 语法：候选 SQL 未执行（按要求不执行 MySQL DDL），仅做静态语法审阅；T04 已记录风险点（JSON 默认值、CHECK、`VARBINARY` 长度）。

## 6. 对后续交付的影响

- 第 11 阶段输入（T07）必须使用 **13 张上游管理表** 与 **10 个上游 FK**；`agent_datasource_tables` 需列入迁移与授权核对清单。
- T05 复用矩阵与 T06 技术债矩阵应以本报告 D-02/D-04/D-06/D-07/D-08 为设计侧输入；这些缺陷不改变 POC 结论，但会影响正式实现的表结构与约束设计。
- 评审建议：先按 D-01/D-02 修正设计文档（不改代码、不改 SQL 候选文件），再进入第 11 阶段；D-03–D-17 可作为勘误随评审稿一并处理。
