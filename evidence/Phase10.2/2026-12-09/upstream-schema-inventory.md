---
title: 上游数据库结构与候选清单核验（T03/T04）
phase: '10.2'
status: review-ready
date: '2026-12-09'
baseline_upstream: 27e7baa85db868a7364a977031f8f705d5988f1c
baseline_dev: 68494f10e59d6169167e564568b122fc24156079
sources:
  - data-agent-management/src/main/resources/sql/schema.sql（272 行，16,736 字节，13 张表）
  - data-agent-management/src/main/resources/sql/data.sql（11,484 字节，仅 4 张表种子）
  - data-agent-management/src/main/resources/application.yml
  - docs/06.upstream/phase10.2/Database-Design-V2.0.md
  - docs/06.upstream/phase10.2/schema-model.json（51 表/521 列/138 逻辑引用/0 外键）
  - docs/06.upstream/phase10.2/sql/01-schema-candidate.sql（51 张 CREATE TABLE/0 外键）
  - POC 证据 evidence/S3/mysql-saver-bytecode.txt（GRAPH_* DDL 字节码）
  - POC 证据 evidence/S3/S3-report-sse-analysis.md:56-57
---

# 上游数据库结构与候选清单核验

## 1. 范围与口径

- “上游”指正式 `dev` HEAD（`68494f1`）中实际被 Spring Boot 初始化/运行时访问的 MySQL 结构，不含候选 `fin_*` 设计。
- 上游基线 `27e7baa8` 是 `dev` HEAD 的祖先；`27e7baa8..HEAD` 仅改动 `application.yml` 一处默认口令（`root`→`12345678`，`application.yml:18`），`schema.sql`、`pom.xml`、`package.json` 均无变化（`git diff --name-only` 实测）。
- 上游表 = 10 张业务/配置表 + 3 张会话/知识/表选择表 = 13 张（见 §2）；另有 2 张 Graph 运行时表由依赖库在启动时 `CREATE TABLE IF NOT EXISTS` 创建，1 张 Spring AI ChatMemory 表由 `initialize-schema: always` 触发创建（见 §4）。
- 候选清单 = 51 张 `fin_*` 表、521 列、138 条本地逻辑引用、0 条物理外键；其中 6 张为 V0.2 形态（`fin_entity_version`、`fin_draft_transfer`、`fin_snapshot_transfer`、`fin_risk_result`、`fin_risk_review`、`fin_query_projection`），V0.1 实际启用 45 张（Database-Design-V2.0.md:123,131,135,142,143,150,158）。

## 2. 上游 13 张表清单

| # | 表 | 列数 | 主键 | 外键 | 关键索引 | Java 实体 / Mapper | 用途/分类 |
|---|---|---|---|---|---|---|---|
| 1 | `agent` | 13 | `id` (INT AI) | 无 | `idx_name`、`idx_status`、`idx_category`、`idx_admin_id` | `Agent` / `AgentMapper` | 业务主体（智能体） |
| 2 | `business_knowledge` | 11 | `id` | `agent_id→agent` CASCADE | `idx_business_term`、`idx_agent_id`、`idx_is_recall`、`idx_embedding_status`、`idx_is_deleted` | `BusinessKnowledge` / `BusinessKnowledgeMapper` | 业务知识 |
| 3 | `semantic_model` | 13 | `id` | `agent_id→agent` CASCADE | `idx_agent_id`、`idx_field_name`、`idx_status` | `SemanticModel` / `SemanticModelMapper` | 语义模型 |
| 4 | `agent_knowledge` | 18 | `id` | `agent_id→agent` CASCADE | `idx_agent_id_status`、`idx_embedding_status`、`idx_is_deleted` | `AgentKnowledge` / `AgentKnowledgeMapper` | 文档/QA/FAQ 知识 |
| 5 | `datasource` | 15 | `id` | 无 | `idx_name`、`idx_type`、`idx_status`、`idx_creator_id` | `Datasource` / `DatasourceMapper` | 数据源（含口令） |
| 6 | `logical_relation` | 11 | `id` | `datasource_id→datasource` CASCADE | `idx_datasource_id`、`idx_source_table(datasource_id,source_table_name)` | `LogicalRelation` / `LogicalRelationMapper` | 逻辑外键配置 |
| 7 | `agent_datasource` | 6 | `id` | `agent_id→agent`、`datasource_id→datasource` CASCADE | `uk_agent_datasource(agent_id,datasource_id)`、`idx_agent_id`、`idx_datasource_id`、`idx_is_active` | `AgentDatasource` / `AgentDatasourceMapper` | 智能体-数据源绑定 |
| 8 | `agent_preset_question` | 7 | `id` | `agent_id→agent` CASCADE | `idx_agent_id`、`idx_sort_order`、`idx_is_active` | `AgentPresetQuestion` / `AgentPresetQuestionMapper` | 预设问题 |
| 9 | `chat_session` | 8 | `id` VARCHAR(36) UUID | `agent_id→agent` CASCADE | `idx_agent_id`、`idx_user_id`、`idx_status`、`idx_is_pinned`、`idx_create_time` | `ChatSession` / `ChatSessionMapper` | 会话（上游） |
| 10 | `chat_message` | 7 | `id` BIGINT AI | `session_id→chat_session` CASCADE | `idx_session_id`、`idx_role`、`idx_message_type`、`idx_create_time` | `ChatMessage` / `ChatMessageMapper` | 消息（上游） |
| 11 | `user_prompt_config` | 12 | `id` VARCHAR(36) UUID | 无（`agent_id` 可空） | `idx_prompt_type`、`idx_agent_id`、`idx_enabled`、`idx_prompt_type_enabled_priority` 等 | `UserPromptConfig` / `UserPromptConfigMapper` | 用户 Prompt 配置 |
| 12 | `agent_datasource_tables` | 4 | `id` AUTO | `agent_datasource_id→agent_datasource`（UPDATE/DELETE CASCADE） | UK `(agent_datasource_id,table_name)` | 无实体 / `AgentDatasourceTablesMapper`（注解 SQL） | 数据源已选表 |
| 13 | `model_config` | 19 | `id` | 无 | 无显式索引 | `ModelConfig` / `ModelConfigMapper` | 模型配置（含 api_key/代理口令） |

合计 144 列、10 个物理外键。实体 12 个、Mapper 13 个，无 Mapper XML；唯一的无实体表 `agent_datasource_tables` 由 `AgentDatasourceTablesMapper` 直接以注解 SQL 访问（`mapper/AgentDatasourceTablesMapper.java:30,57`），因此没有对应实体类。

### 2.1 逐表要点与按表风险

- `agent`：`api_key VARCHAR(255) COMMENT '访问 API Key，格式 sk-xxx'`（schema.sql:10），`api_key_enabled`（:11）。密钥既可为 bcrypt 新格式（`{bcrypt}…::后四位`），也可为历史明文；`ApiKeyCredentialService.matches` 对非 `{` 开头的存量值按 **明文等值比较**（`security/ApiKeyCredentialService.java:34-40`），属于过渡兼容而非加密存储。
- `agent` 的 `api_key` 生成/回显：`AgentController.java:162` 将原值放回 `ApiKeyResponse`，前端可拿到明文（列表接口是否同样返回需后续核验，当前标 NOT_VERIFIED）。
- `business_knowledge` / `semantic_model` / `agent_knowledge`：均为 `agent_id` 级联删除；知识表带 `embedding_status`、`error_msg`、`is_deleted`、`is_resource_cleaned`，向量资源清理依赖应用补偿（:`35-37`、`79-80`、`88-89`）。
- `datasource`：`password VARCHAR(255) NOT NULL COMMENT '密码（加密存储）'`（:106），但代码在 `DatasourceServiceImpl.java:196` 直接 `config.setPassword(datasource.getPassword())` 交给连接池，未见加解密实现；注释与实现不一致，属 **凭证保护缺口**（见 §8、TD-015）。
- `logical_relation`：仅按 `datasource_id` 级联；`source_table_name`/`target_table_name` 为逻辑关联，不是物理外键；被 `DatasourceController`、`DatasourceServiceImpl`、`TableRelationNode` 使用。
- `agent_datasource` + `agent_datasource_tables`：两级绑定；`agent_datasource_tables` 的 `ON UPDATE CASCADE` 在 MySQL 中合法但与其他表仅 `ON DELETE CASCADE` 的惯例不一致（非缺陷，记录）。
- `chat_session` / `chat_message`：会话 ID 为 UUID 字符串（36），消息主键为 BIGINT 自增；`chat_message.metadata JSON` 承载 SQL/结果元数据；消息与会话强级联，删除会话即物理删除消息，**无软删除/审计保留**。
- `user_prompt_config`：`agent_id` 可空表示全局；`priority DESC` 与 `display_order ASC` 两个方向并存，容易在“同优先级取哪条”上产生歧义（设计侧需固定排序规则）。
- `model_config`：`api_key`、`proxy_password` 均为明文列（:253、:269）；`ModelConfigConverter.java:44` 原样映射 `apiKey`，仅在 DTO 层做掩码/省略（需按接口逐个确认）。
- `model_config` 无 `is_active` 唯一约束（仅普通列），可同时激活多个 CHAT 模型；S5 环境正是 3 个 CHAT（1 个 active）——选择逻辑依赖服务层而非数据库约束。

## 3. 上游 12/13 表口径差异

- `Database-Design-V2.0.md`（上游表清单处）列 12 张表，未包含 `agent_datasource_tables`；`schema.sql` 实际 13 张，且第 232 行以**小写** `create table if not exists agent_datasource_tables` 建表（与其他表大小写风格不同）。
- 影响：设计文档的“12 张上游表”不是完整集合；任何按 12 表做“空库初始化验证”的方案都会漏建 `agent_datasource_tables`，导致“数据源已选表”功能在空库上失败。
- 修正建议见 `design-revision-proposals.md` R-01。

## 4. 运行时创建的表（不在 schema.sql）

### 4.1 `GRAPH_THREAD` / `GRAPH_CHECKPOINT`

来源：`data-agent-management/pom.xml:273-274` 引入 `spring-ai-alibaba-graph-core:1.1.2.2`；`DataAgentConfiguration.java:306` 构造 `MysqlSaver.builder()`。本机 `~/.m2` 无该 JAR（`com/alibaba/cloud/ai` 为空），故以 POC 归档的字节码证据为准（`evidence/S3/mysql-saver-bytecode.txt:830-838`，与 `S3-report-sse-analysis.md:56-57` 一致）：

```sql
CREATE TABLE IF NOT EXISTS GRAPH_THREAD (
   thread_id VARCHAR(36) PRIMARY KEY,
   thread_name VARCHAR(255),
   is_released BOOLEAN DEFAULT FALSE NOT NULL
);
CREATE TABLE IF NOT EXISTS GRAPH_CHECKPOINT (
   checkpoint_id VARCHAR(36) PRIMARY KEY,
   thread_id VARCHAR(36) NOT NULL,
   node_id VARCHAR(255),
   next_node_id VARCHAR(255),
   state_data JSON NOT NULL,
   saved_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
   CONSTRAINT GRAPH_FK_THREAD FOREIGN KEY(thread_id)
       REFERENCES GRAPH_THREAD(thread_id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX IDX_GRAPH_THREAD_NAME_RELEASED
  ON GRAPH_THREAD(thread_name, is_released);
```

- 写入语义：`INSERT INTO GRAPH_THREAD (thread_id, thread_name, is_released) VALUES (?, ?, FALSE) ON DUPLICATE KEY UPDATE thread_id = thread_id`；检查点写入为 `INSERT INTO GRAPH_CHECKPOINT(...) SELECT ?, thread_id, ?, ?, ? FROM GRAPH_THREAD WHERE thread_name = ? AND is_released = FALSE`（字节码 :307-311）；读取按 `thread_name` 连接、`is_released != TRUE`、按 `saved_at DESC`（:175）。
- `state_data` 为 JSON，POC 证据显示二进制状态以 `{binaryPayload: base64}` 形式存入（`S3-report-sse-analysis.md`），因此单检查点大小受 `max_allowed_packet` 与 JSON 列限制。
- 该库还提供 `DROP TABLE IF EXISTS GRAPH_CHECKPOINT / GRAPH_THREAD`（字节码 :813-816），需在部署脚本中禁用它，否则误调用会丢全部检查点。
- 线程 ID 固定 36 字符 UUID，`thread_name` 承担“会话/图实例”检索键；多租户/多项目隔离只能靠 `thread_name` 编码，表本身无 tenant/project 列（候选 `fin_task.graph_thread_ref` 通过应用层绑定补齐）。
- 建表发生在应用启动（`initTables`），需要账号具备 DDL + `ALTER`/`INDEX` 权限；若生产账号只有 DML 权限，启动即失败（TD-006/TD-008 前置条件）。

### 4.2 `SPRING_AI_CHAT_MEMORY`

`application.yml:28-33` 设置 `spring.ai.chat.memory.repository.jdbc.initialize-schema: always`，因此启动时会由 Spring AI JDBC 仓储创建会话记忆表。**本地无该表 DDL，本机也无法从依赖源码/字节码复核其列与索引**，标 NOT_VERIFIED。影响：候选设计若假设“聊天记忆仅存上游 `chat_message`”，会漏掉第三张运行时表及其写入放大；需在 Phase 11 空库验证中显式纳入。

### 4.3 未被任何表覆盖的执行记录

上游没有 SQL 执行记录、工具调用审计、报告版本、指标结果等表；`GraphServiceImpl` 的 SSE 事件只经 `Sinks` 广播，不落库。因此候选清单中 `fin_tool_execution`、`fin_task_event`、`fin_metric_result`、`fin_report_*` 等不是“重复造表”，而是补齐上游缺失的持久化能力（S3 复用矩阵的结论一致）。

## 5. 候选 51 表与上游的边界

- 三个独立来源完全一致：`schema-model.json` 51 个顶层键、`01-schema-candidate.sql` 51 个 `CREATE TABLE`、设计文档 51 个 `### \`fin_*\`` 标题与 §3 清单 51 行。
- 51 表 = 47 张沿用 V1.1 + 4 张调整（`fin_conversation`/`fin_message`/`fin_task`/`fin_query_projection`）。
- 521 列：`schema-model.json` 各表 `cols` 求和 521，与 `01` 每表列定义行数逐表一致（本次抽检 `fin_task`、`fin_conversation`、`fin_message`、`fin_query_projection` 与 JSON 完全一致）。
- 138 条逻辑引用：`03-logical-references-audit.sql` 中 `AS relation_name`/`SELECT`/`FROM \`fin_...\`` 均为 138；与 `schema-model.json` 的 `logical_references` 多重集逐项相同。
- 物理外键 0：`01`/`02`/`03` 中 `FOREIGN KEY`、`REFERENCES` 字面均为 0；`schema-model.json` 51 个 `fk` 均为空。**该口径只对 51 张 `fin_*` 成立**；上游 `schema.sql` 有 10 个物理外键，POC 运行时还有 `GRAPH_FK_THREAD`，不能把“全库 0 外键”当作事实。
- 键与约束字面统计（`01`）：`PRIMARY KEY` 51、`UNIQUE KEY` 33、普通 `KEY` 67、`CHECK (` 28。50 张表为复合主键，仅 1 张单列主键（`fin_tenant`），与“所有业务表带 tenant_id/project_id”的设计一致。

### 5.1 4 张调整表的字段级对照

| 候选表 | 上游语义 | 候选关键列 | 上游对应列/类型 | 兼容性判断 |
|---|---|---|---|---|
| `fin_conversation` | `chat_session` 绑定 | `upstream_namespace VARBINARY(64) NOT NULL`、`upstream_session_ref VARBINARY(190) NULL`、`upstream_agent_ref VARBINARY(190) NOT NULL`、`binding_status`、`authz_revision` | `chat_session.id VARCHAR(36)`、`chat_session.agent_id INT` | 值域可容纳（36≤190），但 **VARBINARY 存储字符串/UUID 需应用层显式编码**；无物理外键，跨库一致性靠应用；`binding_status='BOUND'` 时 session_ref 非空有 CHECK 保护（SQL `:747-748`） |
| `fin_message` | `chat_message` 证据索引 | `upstream_message_ref VARBINARY(190) NOT NULL`、`content_sha256 BINARY(32)`、`references_json JSON` | `chat_message.id BIGINT`、`chat_message.content MEDIUMTEXT` | 上游 BIGINT 主键需转成字节串存入 190 长 VARBINARY；**不存正文**，只存摘要哈希与结构化结果引用，避免与上游正文双写；`id BIGINT NOT NULL` 无自增，需应用生成 |
| `fin_task` | 业务任务 + Graph 运行绑定 | `graph_namespace VARBINARY(64)`、`graph_thread_ref VARBINARY(190)`、`conversation_id BIGINT`、`checkpoint_ref`、`fencing_token`、`lease_until` | `GRAPH_THREAD.thread_id VARCHAR(36)`（运行时表） | 值域可容纳；`UNIQUE KEY (graph_namespace, graph_thread_ref)` 在两列可空时对 PENDING 任务不生效（MySQL 多行 NULL 不冲突），“单任务唯一绑定”只对已绑定阶段成立（SQL `:687` + CHECK `:697`） |
| `fin_query_projection` | `datasource` 只读投影 | `dataset_ref VARCHAR(255)`、`credential_ref VARCHAR(255)`、`upstream_namespace VARBINARY(64) NULL`、`upstream_datasource_ref VARBINARY(190) NULL`、`source_identity_sha256` | `datasource.id INT`、`datasource.password VARCHAR(255)` | 只存“凭证引用”而非口令，方向正确；上游 `datasource.id` 为 INT，转 VARBINARY 后无法数据库级 JOIN，需应用层按 `(namespace, ref)` 解析 |

结论：4 张调整表在**值域**上与上游相容，但在**类型/约束**上不追求物理兼容（VARBINARY 代替 VARCHAR/INT、无跨库外键），这与“上游表不改、候选表独立 schema”的边界一致；代价是所有关联必须在应用层编码/解码并保证幂等，需在 TD-016 的空库对账中验证。

## 6. 引用与约束的已知问题（源码/DDL 可复现）

| 编号 | 问题 | 证据 | 影响 |
|---|---|---|---|
| DB-01 | 文档列 12 张上游表，实际 13 张（漏 `agent_datasource_tables`） | `schema.sql:232`；Database-Design-V2.0.md 上游清单 | 空库验证漏建表 |
| DB-02 | `fin_conversation` 的 `uk_1 (tenant_id, project_id, analysis_id, id)` 包含主键列 `id`，主键已唯一，该唯一键不增加约束力 | SQL `:743`；文档 `:1332` | 冗余索引，写入放大 |
| DB-03 | `fin_draft_member`/`fin_snapshot_member` 主键 `(tenant,proj,draft,txn)` 已保证一草稿一交易一行；额外 UK 再加 `record_version`（SQL `:822-824`、`:916` 段）在关系上被主键蕴含、无额外约束力，但其列组合暗示“一交易多版本”，与主键语义矛盾 | SQL `:822-824`、`:916` 段 | 冗余索引 + 语义歧义：成员表究竟“一交易一行”还是“一交易多版本”未定义 |
| DB-04 | 4 张调整表的 `created_at` 不在最后一列，与其余 47 表惯例相反，且无迁移/版本说明 | `fin_task` SQL `:680` 后仍有 4 列；`fin_conversation` `:735` 后 5 列；`fin_message` `:760` 后 2 列；`fin_query_projection` `:799` 后 3 列 | 代码生成/ORM 映射易错位；风格不一致 |
| DB-05 | `fin_config_version` 声称覆盖模板/字典/计算器/风险/报告版本，但 `02` 只播 `METRIC/DQ/RISK` 三类，`config_type` 无 CHECK 枚举 | `02-dictionary-catalog-demo.sql:4-73`；SQL `:309` | 字典/维度/口径在物理层无落点，V0.1 无法仅靠种子数据启动 |
| DB-06 | `validation.json` 的 `tables:107` 是 Markdown 表格行数，与 `tables:51` 不是同一度量 | `validation.json:2,24` | 自动化脚本若按 107 校验会误报 |
| DB-07 | 6 张 V0.2 表被计入 51，但 V0.1 实际启用 45；文档未并列两个数字 | Database-Design-V2.0.md:123,131,135,142,143,150,158 | 验收范围歧义 |
| DB-08 | `agent.api_key` 兼容明文比较、`datasource.password` 与 `model_config.api_key/proxy_password` 明文列 | `ApiKeyCredentialService.java:34-40`；`schema.sql:106,253,269` | 凭证保护缺口（TD-015） |

## 7. 凭证与敏感数据观察（仅结构，不涉及真实值）

| 位置 | 现状 | 风险等级 | 说明 |
|---|---|---|---|
| `datasource.password` | 明文列 + 直接传给连接池 | 高 | 注释称加密，代码未见加解密；DB 备份/只读账号即可获取数据源口令 |
| `model_config.api_key` | 明文列；DTO 层掩码 | 高 | 管理端接口若鉴权缺失（§7 下方）可被读取 |
| `model_config.proxy_password` | 明文列 | 中 | 代理凭证 |
| `agent.api_key` | 新值为 bcrypt，存量明文可等值匹配；接口可回显原值 | 高 | 过渡期兼容削弱“已加密”结论 |
| `application.yml` 默认口令 | `root/12345678` 默认值 | 低-中 | 仅在未设环境变量时生效，属配置卫生问题 |
| `chat_message.content` | 明文正文，无加密/保留期 | 中 | 会话正文可能含客户财务信息 |

补充鉴权事实：`WebFluxSecurityConfiguration.java:65-68` 仅对 `GET /api/stream/search` 要求认证，**其余所有端点 `permitAll`**；且 `AgentApiKeyReactiveAuthenticationManager.java:52-56` 在 `api_key_enabled != 1` 时直接放行、不校验密钥。该事实直接影响 TD-001/TD-005/TD-015 的退出条件设计，列入 `design-revision-proposals.md` R-02。

## 8. 未验证项（NOT_VERIFIED）

1. `SPRING_AI_CHAT_MEMORY` 的真实 DDL、索引与保留策略（依赖库版本 1.1.2 的 SQL 初始化脚本未落地到仓库）。
2. `spring-ai-alibaba-graph-core:1.1.2.2` JAR 级字节码核对（本机无该 JAR；仅使用 POC 归档字节码转储，属二手证据）。
3. `agent` 列表/详情接口是否回显 `api_key` 明文（仅确认 `AgentController:162` 的单条响应路径）。
4. 生产部署账号是否具备 `CREATE TABLE`/`ALTER`/`CREATE INDEX` 权限（POC 用 root/高权账号）。
5. `data.sql` 种子是否覆盖 13 张表（实测仅 `agent`、`business_knowledge`、`semantic_model`、`agent_knowledge` 四类）。

## 9. 结论

上游结构已逐表核实：13 张表、144 列、10 个物理外键、12 个实体、13 个 Mapper；运行时另有 2 张 Graph 表（字节码级证据）和 1 张 Spring AI 记忆表（NOT_VERIFIED）。候选 51 表/521 列/138 逻辑引用/0 外键的口径可复现，4 张调整表与上游在值域上相容、类型上刻意解耦。主要缺口集中在：上游 12/13 表口径、4 张调整表的列序与冗余唯一键、`fin_config_version` 种子覆盖、以及凭证明文与鉴权面过大。以上均不影响 T04 结论，但应在第11阶段输入中显式承接。
