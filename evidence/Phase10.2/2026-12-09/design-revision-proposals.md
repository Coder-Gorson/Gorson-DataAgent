# 第10.2阶段 设计修订建议（T03/T05 产出）

- 日期：2026-12-09
- 性质：**建议稿，不修改任何设计原件**。所有条目均给出源码/文件证据；采纳与否由评审决定。
- 依据：`design-consistency-review.md`、`upstream-schema-inventory.md`、`reuse-and-technical-debt-matrix.md`、`poc-v1.0` 源码、`schema.sql`、候选 SQL/JSON。
- 优先级：P0 = 进入第 11 阶段前必须修正（影响迁移/安全）；P1 = 第 11–12 阶段修正（影响实现正确性）；P2 = 文档勘误，可随评审稿处理。

## 0. 建议摘要

| 编号 | 优先级 | 对象 | 一句话建议 |
|---|---|---|---|
| P-01 | P1 | DB 文档 §3 图引用 | 将 `ER-V2.0.dot` 改为 `ER-00..07.dot` 或补聚合图 |
| P-02 | **P0** | 上游表口径（DB/S3/冻结任务/README） | 12 张改为 13 张，补 `agent_datasource_tables` |
| P-03 | P1 | DB 文档 `:23` | “0 外键”限定语前置到摘要 |
| P-04 | P1 | 4 张调整表 DDL | `created_at` 调整为末列 |
| P-05 | P2 | `fin_conversation` UK | 删除含主键列的冗余 UK |
| P-06 | P1 | `fin_draft_member`/`fin_snapshot_member` | 明确多版本语义并改 PK/UK |
| P-07 | P1 | `fin_task` UK | 可空列唯一约束改为生成列/哨兵值 |
| P-08 | P1 | `fin_config_version` | 补 DICT/TEMPLATE/REPORT 种子与 `config_type` CHECK |
| P-09 | P2 | DB 文档 `:17/:158` | 并列“V0.1 45 张 / 候选 51 张” |
| P-10 | P2 | README | 增加 V2.1 任务书索引 |
| P-11 | P2 | ADR-10 `:28/:35` | 更新 POC 分支与本地 Git 访问状态 |
| P-12 | P2 | ADR-10 `:31/:42` | 区分“构建日志”与“同题 SQL 回归日志” |
| P-13 | P2 | ADR/环境记录 | 记录 Maven 3.9.15/JDK 21 与 wrapper/`java.version` 的差异 |
| P-14 | P2 | Version-Task `:169` | 统一 `...V1.0-fixed` 与仓库文件名 |
| P-15 | P2 | `validation.json` | `docs.*.tables` 改名 `markdown_tables` |
| P-16 | P2 | S5 文档 | 注明 16/37 与 17/39 的版本差异来源 |
| P-17 | **P0** | 上游入口安全（TD-017） | 管理端点默认拒绝、关闭旁路、不回显密钥 |
| P-18 | **P0** | 凭证存储（TD-018） | 加密或外部密钥管理，禁止明文列 |
| P-19 | P1 | 4 表约束（TD-019） | 与 P-04/P-06/P-07/P-08 合并实施 |

## 1. P0 建议（进入第 11 阶段前）

### P-02 上游管理表 12 → 13

- 证据：`data-agent-management/src/main/resources/sql/schema.sql` 共 13 个 `CREATE TABLE`，第 232 行 `create table if not exists agent_datasource_tables`；该表有 4 列（id、agent_datasource_id、table_name、create_time），`UNIQUE KEY uk_agent_datasource_table (agent_datasource_id, table_name)`，2 个 FK 指向 `agent_datasource`，均 `ON DELETE CASCADE ON UPDATE CASCADE`；Java 侧由 `mapper/AgentDatasourceTablesMapper.java:30,57` 的注解 SQL 读写，无独立 Entity。
- 出现位置：`Gorson-DataAgent-Database-Design-V2.0.md`（“12 张上游管理表”）、`S3-reuse-matrix.md:27`（“12 CREATE TABLE”）、`Gorson-DataAgent-POC-Freeze-Codex-Task.md:49`（“上游12管理表”）、`README.md`（概述）。
- 建议改法（文档级）：
  1. 全文“12 张”改为“13 张”，并补一行：`agent_datasource_tables`——Agent 与 Datasource 的授权表，按“数据源×物理表”授权，是 TD-005 数据面白名单的现有落点。
  2. 在表清单中补它的键与级联关系，注明“无独立领域对象，由 Mapper 注解 SQL 访问”。
  3. 同步更新 T07 的迁移范围（13 表）与 T04 清单（已按 13 表输出）。
- 影响：若维持 12，第 11 阶段会漏迁该表，导致数据源表级授权在正式环境失效；这是本次唯一影响迁移完整性的口径缺陷。
- 验证：以 `git show poc-v1.0:data-agent-management/src/main/resources/sql/schema.sql | grep -c 'CREATE TABLE'` = 13 为准；修正后文档与源码逐表比对通过。

### P-17 上游入口安全（TD-017）

- 证据：
  - `config/WebFluxSecurityConfiguration.java:65-68`：`pathMatchers(GET, "/api/stream/search").authenticated().anyExchange().permitAll()`；即除该 GET 外，全部管理/查询端点匿名可访问。
  - `security/AgentApiKeyReactiveAuthenticationManager.java:53-55`：`if (!Integer.valueOf(1).equals(agent.getApiKeyEnabled())) return authenticated(agentId);`——Agent 关闭 API Key 时，携带任意/空 key 也可通过认证。
  - `controller/AgentController.java:163`：重置 API Key 返回 `new ApiKeyResponse(apiKey, apiKeyEnabled)`，原始密钥进入响应；结合上一条，匿名调用即可重置并取得新密钥。
- 建议（仅设计层，不改代码）：
  1. 在 System-Architecture/ADR-10 增加“入口安全基线”一节：管理端点默认 `denyAll` 或要求管理员会话；仅显式白名单开放。
  2. 明确 `api_key_enabled=0` 的语义为“不允许外部调用”，而非“免鉴权”；建议改为拒绝并提示启用。
  3. 重置密钥响应只返回掩码/一次性提示，不返回明文；审计记录操作者。
  4. 将上述三点挂到 TD-017 的退出条件（已在复用矩阵中登记）。
- 影响：POC 为本地实验可接受；正式环境若照搬，等于管理面无鉴权，属 P0 安全缺陷。
- 验证：安全测试用例（匿名访问管理 API→401/403；关闭 key→拒绝；重置响应不含明文）。

### P-18 凭证存储（TD-018）

- 证据：`schema.sql:106` `password VARCHAR(255) NOT NULL COMMENT '密码（加密存储）'`，但 `service/datasource/DatasourceServiceImpl.java:196` 直接 `config.setPassword(datasource.getPassword())`，无解密步骤；`schema.sql:253` `model_config.api_key`、`:269` `proxy_password` 均为明文列；`security/ApiKeyCredentialService.java:42-44` 对非 `{` 开头的存量 key 走明文等值比较（兼容路径）。
- 建议：
  1. 设计层明确“凭证列必须加密存储（KMS/信封加密）”，并在 DB 设计文档标注加密方式与轮换策略。
  2. `datasource.password`、`model_config.api_key`、`proxy_password` 增加“加密存储/不落日志”约束；迁移脚本不得打印原值。
  3. 兼容路径的明文比较在正式版移除，或限定为一次性迁移使用。
- 影响：当前 POC 的本地配置与本机证据含默认口令（`application.yml:18` root/12345678），仅限实验；正式环境必须整改。
- 验证：凭证扫描（日志/响应/证据）无明文；加密列写入/读取往返测试；轮换演练。

## 2. P1 建议（第 11–12 阶段）

### P-01 ER 图引用修正

- 证据：`Gorson-DataAgent-Database-Design-V2.0.md:52-100` 引用 `ER-V2.0.dot`（部分带 `Gorson-DataAgent-` 前缀）；`diagrams/` 实际为 `ER-00.dot`–`ER-07.dot`，共 8 张；`validation.json` 的 `diagrams:19` 与 19 个 DOT 文件一致。
- 建议：改为逐张引用 `ER-00..ER-07`（按域说明），或在 `diagrams/` 新增聚合文件 `ER-V2.0.dot` 后再保留原引用；不要同时保留失效链接。
- 验证：文档内所有 `diagrams/*.dot` 链接在仓库中可解析（可用脚本检查）。

### P-03 “0 外键”限定语前置

- 证据：DB 文档 `:23` 写“51 张自研业务表无物理外键”，`:50` 才补充“上游既有 FK 及级联先保留为候选策略”；上游 `schema.sql` 实测 10 个 FK（含 2 个 `ON DELETE CASCADE`）。
- 建议：在摘要首句改为“51 张 `fin_*` 自研表无物理外键；上游 13 张管理表保留 10 个物理外键（含 2 个级联）”，避免被读成“全库 0 外键”。
- 验证：全文搜索“外键”无歧义表述。

### P-04 4 张调整表 `created_at` 列序

- 证据：`sql/01-schema-candidate.sql` 中 `fin_task` 的 `created_at`（`:680`）后仍有 4 列（`:681-684`）、`fin_conversation`（`:735`）后 5 列（`:736-740`）、`fin_message`（`:760`）后 2 列（`:761-762`）、`fin_query_projection`（`:799`）后 3 列（`:800-802`）；其余 47 表 `created_at` 为末列（如 `:186`、`:200`、`:316`）。
- 建议：将 4 表的 `created_at` 移至最后一列，保持全库一致；若故意保留（便于审计追加列），需在文档注明例外与迁移策略。
- 验证：对 51 表做“末列是否为 `created_at`”的脚本检查。

### P-06 `fin_draft_member`/`fin_snapshot_member` 版本语义

- 证据：`01:410` 主键 `(tenant_id, project_id, draft_id, transaction_id)`，`:411` 唯一键再加 `record_version`；`fin_snapshot_member` 同构（`:474` 主键、`:475` 唯一键）。PK 已保证“一草稿一交易一行”，UK 的 `record_version` 在 PK 不变时无法产生第二行，二者矛盾。
- 建议：先明确业务语义——(a) 若同交易允许多版本，PK 应改为 `(..., record_version)`，并增加“当前版本”指针；(b) 若只保留最新版本，删除含 `record_version` 的 UK，`record_version` 作为普通列。二者择一写入设计。
- 验证：约束负例（同交易插入第二版本）符合预期。

### P-07 `fin_task` 可空唯一键

- 证据：`01:687` UK `(graph_namespace, graph_thread_ref)`，两列为可空（`:682-683`）；MySQL 唯一索引允许多个 NULL，未绑定 Graph 的任务（PENDING）不受唯一约束；`:697` CHECK 仅保证两个字段同空/同非空。
- 建议：用生成列 `thread_key = COALESCE(CONCAT(graph_namespace,':',graph_thread_ref), CONCAT('unbound:',id))` 建唯一索引，或规定未绑定任务不写入该 UK 的列并靠应用层幂等键约束；设计中写明选择。
- 验证：并发创建同 thread 任务只有一个成功；PENDING 任务可重复创建但业务幂等键唯一。

### P-08 `fin_config_version` 覆盖范围

- 证据：`sql/02-dictionary-catalog-demo.sql:4-73` 只播 `METRIC`/`DQ`/`RISK` 三类；`01:82` `config_type VARCHAR(32)` 无 CHECK 枚举（`:90-91` 仅 PK/UK）；文档 `:112` 声称覆盖“模板、字典、计算器配置、风险与报告规则版本”。
- 建议：补 `DICT`/`TEMPLATE`/`REPORT`/`CALCULATOR` 的种子或明确由其他表承担；给 `config_type` 加 CHECK；在文档中列出“版本化对象清单 ↔ 表/字段”映射。
- 验证：按 config_type 枚举逐类存在可查询的版本记录。

## 3. P2 建议（文档勘误）

| 编号 | 位置 | 建议 |
|---|---|---|
| P-05 | `01:743`、DB 文档 `:1332` | 删除 `fin_conversation` 的 UK `(tenant,project_id,analysis_id,id)`（含主键列 `id`，冗余） |
| P-09 | DB 文档 `:17`、`:158` | 并列写明“候选 51 张；V0.1 启用 45 张（6 张 V0.2）” |
| P-10 | `README.md:23-30` | 增加 `Gorson-DataAgent-Phase10.2-Codex-Task-V2.1.md` 索引 |
| P-11 | ADR-10 `:28`、`:35` | 更新为“Phase10.2 已核验 POC HEAD=8093bd6；本轮已只读访问本地 Git” |
| P-12 | ADR-10 `:31`、`:42` | 分别注明“1814 构建日志已核对”“普通 SQL 同题回归日志缺失”，避免读成矛盾 |
| P-13 | `pom.xml:31`、`.mvn/wrapper/maven-wrapper.properties` | 记录实际构建使用 JDK 21 + Maven 3.9.15，与 `java.version=17`/wrapper 3.9.12 的差异；第 11 阶段统一环境或以 wrapper 为准 |
| P-14 | Version-Task `:169` | `Functional-Specification-V1.0-fixed` 改为仓库实际文件名（内容 108 项一致） |
| P-15 | `validation.json:24` | `docs.*.tables` 改名 `markdown_tables`，与顶层 `tables:51` 区分 |
| P-16 | S5 文档（拓扑描述处） | 注明 POC 新增 `FINANCIAL_METRIC_NODE` 使 16/37→17/39，非统计错误 |

## 4. 建议的处理顺序与验收

1. **评审前**：P-02、P-17、P-18（P0）；P-01、P-04、P-06、P-07、P-08 可与评审并行准备修订稿。
2. **第 11 阶段启动时**：P-19（4 表约束修订 + 空库执行候选 DDL）、P-13（环境记录）、P-10/P-11/P-12/P-14/P-15/P-16（文档勘误）。
3. **验收方式**：修订后的 DB 文档与 `schema-model.json`/`01` 三源复核；13 表清单与源码 `CREATE TABLE` 数量一致；约束负例测试通过；安全用例通过。
4. **约束**：本建议不改变 POC 代码、不修改正式 dev、不执行 DDL；所有修订在评审通过后由对应阶段实施。
