---
title: Gorson-DataAgent 数据库总体与物理模型设计
type: database-design
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-09'
version: '2.1'
phase: '10.2.1'
tags:
- DataAgent
- 金融科技
- 架构设计
---

# Gorson-DataAgent 数据库总体与物理模型设计 V2.1

> 第10.2.1阶段 V2.1 全量候选设计。51 张 fin_*（521 列、138 条本地逻辑引用、0 物理外键），其中 V0.1 45 张、V0.2 另 6 张。上游 schema.sql 独立包含 13 张管理表、145 列、10 个物理外键，不在 ADR-09 去外键范围内。V2.1 不改变 V2.0 的表、列顺序、键、CHECK 或引用；此前相对 V1.1 的4表调整、47表保留不变。运行时依赖 DDL、跨库 ID 编码及完整生命周期仍须核验。禁止直接执行生产迁移。

## 1. 设计原则

业务表使用 `fin_` 前缀，与官方 DataAgent 表分离。候选 MySQL 8（CHECK 强制执行要求 8.0.16+），InnoDB、utf8mb4。DDL 不创建库、不删除表、不修改现有上游表；仅在空白设计库验证。应用分配正 BIGINT ID（生成器待第11阶段确定），版本序号在聚合锁/乐观版本控制下递增。无外部业务唯一号依赖全局自增。业务时间用 DATE/TIME，审计 DATETIME(6) 统一UTC连接时区；原始时区证据留在原始数据中。金额 DECIMAL(20,2)，指标中间值 DECIMAL(38,16) 为候选持久化精度，计算使用 BigDecimal；溢出报错，显示舍入按07-04。

所有项目级表以 `(tenant_id, project_id, …)` 为主键及逻辑关联键。机构级表以 tenant_id 为前导键。ADR-09（2026-12-04 用户确认）：51张自研业务表均不建立物理外键；138项关联仍作为业务契约，包括可空的草稿基准快照引用。保留原主键、唯一键、CHECK、NOT NULL 与显式索引。保留 V1.1 的候选索引及本次绑定索引覆盖逻辑关联前缀，复用已有索引并消除可覆盖的重复前缀；不强制所有逻辑关联在最终上线时单独建索引，待第11、16阶段按 EXPLAIN、写入吞吐和索引大小裁剪。

项目授权仍由服务端验证，复合逻辑键本身不会阻止错误关联，也不具备 SELECT 权限或行级安全能力。项目头引用S/A、报告指标引用同A；跨表状态、清单一致性、范围内成员关系及JSON引用必须在服务端事务门禁执行。不使用数据库级联删除或外键 RESTRICT；默认由应用层禁止删除仍被引用的记录。

### 1.1 逻辑关联完整性规范（ADR-09）

| 场景 | 强制约束 | 失败处理 |
|---|---|---|
| 新建或修改记录 | 按可信登录上下文和完整复合键验证目标存在、归属及业务状态；禁止仅按 id 验证 | 拒绝写入并回滚，记录脱敏审计 |
| 批量流水导入 | 分批集合查询关联目标、校验清单与数量；避免逐行 N+1；失败行不得进入有效快照 | 保留原始记录及异常清单，阻断不合格发布 |
| 并发新增与删除 | 写入与清理使用同一聚合锁/父记录锁或项目头串行门禁，校验与提交同一事务；不得依赖无锁的先查后写 | 冲突回滚，按明确幂等规则有限重试 |
| D/S/A/R/C 版本引用 | 发布前完整校验引用、归属、成员、状态及清单哈希；已发布不可变记录禁止原地覆盖 | 阻断发布，保留原 current A |
| 归档和清理 | 默认拒绝删除仍有引用的记录；经授权的清理任务遵守依赖顺序，防止并发新增引用，完整审计 | 拒绝或中止，禁止自动级联清理 |
| 定期一致性核查 | 通过只读反连接检查孤立记录；另检查业务状态、JSON引用及版本关系，按项目分批 | 告警、隔离受影响数据并人工确认修复，不自动补造记录 |

应用服务负责事务与授权；Repository 查询/更新必须携带可信机构及项目范围；数据库账号禁止绕过业务写入。测试必须覆盖目标不存在、跨机构/项目引用、错误版本、并发删除与新增、批量部分失败及旧分析保留。逻辑关联检查不替代授权、幂等、租约或数据库唯一约束。

### 1.2 上游管理数据与金融业务数据分工

| 数据域 | 权威所有者 | 正式要求 |
|---|---|---|
| Agent、模型、数据源、知识及语义 | 上游管理库 | 复用管理能力、独立凭证、统一鉴权；配置变更不能授予金融访问权 |
| chat_session / chat_message | 上游管理库 | 原交互正文唯一所有者，金融只保存绑定及证据索引；加密/删除/历史授权未验证前不得接入真实流水 |
| GRAPH_THREAD / GRAPH_CHECKPOINT | 上游运行时 | 仅技术恢复；金融 task 持有 thread 与当前有效 pause ref，不复制整个 checkpoint |
| D/S/A/R、指标、风险、任务、审计 | 金融库 | 业务真值，所有查询绑定可信 tenant/project/version |
| 隔离分析投影 | V0.2 独立只读数据面 | 上游 datasource 只登记受控投影，不访问金融主库 |

上游管理 schema、金融 schema 和分析投影隔离部署（本地可同 MySQL 实例、独立账号）；不跨 schema 建物理外键。ADR-09 限自研 fin_*；上游既有10个 FK 均保留；静态源码中的10个 FK 均含 ON DELETE CASCADE，其中 agent_datasource_tables 的同一 FK 还含 ON UPDATE CASCADE。必须通过应用服务检查业务绑定与引用，禁止原级联删除绕开金融授权；运行库实况待第11阶段核验。详见[上游集成基线](Gorson-DataAgent-Upstream-Integration-Baseline-V2.1.md)。

![ER-00 数据库总体关系（分域）](diagrams/ER-00.svg)

[绘图源文件](diagrams/ER-00.dot) · [SVG](diagrams/ER-00.svg)

## 2. 分域 ER 图

图中实线箭头从被引用表指向引用表，表示逻辑关联；ER-06 虚线为上游应用映射，不是物理约束。1:N 为最大关系概览（部分逻辑关联可空，1:1头指针及唯一键以DDL为准）；仅显示部分字段，省略重复的项目归属与用户关联以减少拥挤。完整逻辑关联、键序以下文和 schema-model.json 为准。

### ER-01

![ER-01 机构、项目与授权](diagrams/ER-01.svg)

[绘图源文件](diagrams/ER-01.dot) · [SVG](diagrams/ER-01.svg)

### ER-02

![ER-02 账户、文件与交易版本](diagrams/ER-02.svg)

[绘图源文件](diagrams/ER-02.dot) · [SVG](diagrams/ER-02.svg)

### ER-03

![ER-03 分类、质量核验与配置](diagrams/ER-03.svg)

[绘图源文件](diagrams/ER-03.dot) · [SVG](diagrams/ER-03.svg)

### ER-04

![ER-04 草稿、快照、发布指针](diagrams/ER-04.svg)

[绘图源文件](diagrams/ER-04.dot) · [SVG](diagrams/ER-04.svg)

### ER-05

![ER-05 分析、指标与证据](diagrams/ER-05.svg)

[绘图源文件](diagrams/ER-05.dot) · [SVG](diagrams/ER-05.svg)

### ER-06

![ER-06 会话、任务与执行记录](diagrams/ER-06.svg)

[绘图源文件](diagrams/ER-06.dot) · [SVG](diagrams/ER-06.svg)

### ER-07

![ER-07 报告修订、引用、审批与审计](diagrams/ER-07.svg)

[绘图源文件](diagrams/ER-07.dot) · [SVG](diagrams/ER-07.svg)

## 3. 表清单、职责复核与版本

| 表 | 领域 | 首次需要 | 相对V1.1 | 职责 |
|---|---|---|---|---|
| `fin_tenant` | 授权 | V0.1 | 保留 | 机构与隔离根 |
| `fin_user` | 授权 | V0.1 | 保留 | 机构内用户，认证身份由可信提供者解析 |
| `fin_role` | 授权 | V0.1 | 保留 | 机构角色及权限映射（权限码受控） |
| `fin_user_role` | 授权 | V0.1 | 保留 | 用户角色分配 |
| `fin_project` | 授权 | V0.1 | 保留 | 单企业尽调项目；当前主体名称仅供工作区显示 |
| `fin_project_member` | 授权 | V0.1 | 保留 | 项目成员和范围授权；机构角色不自动获得流水访问 |
| `fin_config_version` | 配置 | V0.1 | 保留 | 已发布的模板、字典、计算器配置、风险与报告规则版本 |
| `fin_account` | 流水 | V0.1 | 保留 | 稳定账户标识，账户信息版本随快照固定 |
| `fin_account_version` | 流水 | V0.1 | 保留 | 不可变账户资料版本：归属、加密账号、覆盖有效期 |
| `fin_file` | 流水 | V0.1 | 保留 | 原件及替换关系，哈希唯一不泄漏跨项目存在性 |
| `fin_draft` | 版本 | V0.1 | 保留 | 可修订草稿头；固定修订号控制并发 |
| `fin_import_batch` | 流水 | V0.1 | 保留 | 导入批次：每次明确模板版本与草稿，记录行数对账 |
| `fin_raw_record` | 流水 | V0.1 | 保留 | 不可变原始抽取记录，包括失败/排除位置 |
| `fin_transaction` | 流水 | V0.1 | 保留 | 稳定交易ID，不以弱指纹自动合并 |
| `fin_transaction_version` | 流水 | V0.1 | 保留 | 不可变标准记录，含有效性与来源 |
| `fin_transaction_source` | 流水 | V0.1 | 保留 | 同一标准版本的其他原始来源，重复确认证据 |
| `fin_classification_version` | 分类 | V0.1 | 保留 | 不可变分类版本；候选与已确认独立，绑定标准版本 |
| `fin_entity_version` | 关系 | V0.2 | 保留 | 对手实体版本：身份归一化与关系确认依据 |
| `fin_dq_run` | 核验 | V0.1 | 保留 | 固定草稿修订号、规则集及核验结果 |
| `fin_dq_result` | 核验 | V0.1 | 保留 | 每规则每对象的执行结果，含通过/不可核验/错误 |
| `fin_dq_review` | 核验 | V0.1 | 保留 | 追加核验复核意见，旧意见不可覆盖 |
| `fin_snapshot` | 版本 | V0.1 | 保留 | 不可变S头，固定DQ运行和资料范围 |
| `fin_draft_account` | 版本 | V0.1 | 保留 | draft 账户版本与可信覆盖区间清单 |
| `fin_draft_file` | 版本 | V0.1 | 保留 | draft 文件及解析批次清单（含排除依据） |
| `fin_draft_member` | 版本 | V0.1 | 保留 | draft 交易、标准版本、分类版本及对手版本引用 |
| `fin_draft_transfer` | 关系 | V0.2 | 保留 | draft 已确认内部互转配对（两端完整引用） |
| `fin_snapshot_account` | 版本 | V0.1 | 保留 | snapshot 账户版本与可信覆盖区间清单 |
| `fin_snapshot_file` | 版本 | V0.1 | 保留 | snapshot 文件及解析批次清单（含排除依据） |
| `fin_snapshot_member` | 版本 | V0.1 | 保留 | snapshot 交易、标准版本、分类版本及对手版本引用 |
| `fin_snapshot_transfer` | 关系 | V0.2 | 保留 | snapshot 已确认内部互转配对（两端完整引用） |
| `fin_analysis` | 分析 | V0.1 | 保留 | A候选，固定S、代数、计算配置、预期结果清单；完成后不可改 |
| `fin_project_head` | 版本 | V0.1 | 保留 | 项目发布指针与分析目标；一项目一行 |
| `fin_analysis_scope` | 分析 | V0.1 | 保留 | 不可变分析范围：账户/期间/口径/维度/权限策略摘要 |
| `fin_evidence_set` | 分析 | V0.1 | 保留 | 证据清单或可复现查询规范，绑定A与范围 |
| `fin_evidence_member` | 分析 | V0.1 | 保留 | 显式参与/排除/配对证据，固定标准版本 |
| `fin_metric_result` | 分析 | V0.1 | 保留 | 固定指标结果，数值或序列及局限；同A/范围/指标唯一 |
| `fin_risk_result` | 风险 | V0.2 | 保留 | 每规则每范围对象一次执行，质量根因单独映射 |
| `fin_risk_review` | 风险 | V0.2 | 保留 | 人工确认/排除风险线索，独立于A结果 |
| `fin_task` | 任务 | V0.1 | 调整 | 持久化业务任务与Graph运行绑定：幂等、租约、fencing、固定输入、恢复轮次 |
| `fin_task_step` | 任务 | V0.1 | 保留 | 步骤级幂等产物与执行记录 |
| `fin_task_event` | 任务 | V0.1 | 保留 | 可重放SSE事件，递增序号 |
| `fin_conversation` | Agent | V0.1 | 调整 | 金融会话绑定：固定A、权限、上游会话引用；不保存上游标题或正文 |
| `fin_message` | Agent | V0.1 | 调整 | 金融消息证据索引：上游消息引用、摘要哈希、固定A的结构化结果引用；不重复保存消息正文 |
| `fin_tool_execution` | Agent | V0.1 | 保留 | 工具调用审计，记录脱敏参数和结果引用 |
| `fin_query_projection` | Agent | V0.2 | 调整 | 固定A/授权范围的只读投影及上游数据源绑定，不存秘密凭证或真实明细 |
| `fin_report` | 报告 | V0.1 | 保留 | 稳定报告标识 |
| `fin_report_version` | 报告 | V0.1 | 保留 | 不可变报告内容修订；审批状态单独流转 |
| `fin_report_metric_ref` | 报告 | V0.1 | 保留 | 报告章节引用同A指标，禁止跨分析版本拼接 |
| `fin_report_action` | 报告 | V0.1 | 保留 | 提交、退回、审批、发布的追加记录 |
| `fin_report_artifact` | 报告 | V0.1 | 保留 | 授权导出产物元信息，不作为公开链接 |
| `fin_audit_event` | 治理 | V0.1 | 保留 | 追加审计：权限、修订、外发、导出等；支持机构级事件 |

本轮不删除任何金融业务生命周期表。`fin_conversation`、`fin_message` 收缩为绑定及引用，不再独立保存标题/角色/正文；`fin_task` 负责运行绑定与业务恢复轮次，`fin_query_projection` 负责授权数据源身份。其余47表保持V1.1字段/键/关联不变。V0.1不开放V0.2的动态 SQL、对手/风险业务；V0.1 45表与 V0.2新增6表的物理创建时机待第11阶段选型（倾向分阶段迁移）。若只创建45表，fin_draft_member / fin_snapshot_member 的 entity_id、entity_version 必须同为空；不得执行引用缺失 V0.2表的全量对账。使用本包45表候选对账脚本，待V0.2启用后补全。若预建51表，仍须关闭V0.2能力。

### 3.1 绑定与恢复契约

| 字段或对象 | 约束 |
|---|---|
| upstream_namespace | 服务端固定的上游部署身份，稳定且不可由客户端提供；不透明字节标识 |
| upstream_session_ref / upstream_agent_ref | 上游真实ID按确认后的规范编码；namespace/session 唯一，PENDING时session可空 |
| binding_status | PENDING→BOUND/FAILED，BOUND→REVOKED；失败或未绑定不允许提问 |
| upstream_message_ref / content_sha256 | 同一金融C下原消息唯一引用，摘要用于变更检测，不视为匿名化；正文由原聊天历史提供 |
| graph_namespace / graph_thread_ref | 单任务运行与原Graph thread 唯一绑定；重启兼容时同thread恢复，不兼容则终止旧任务并以新任务安全重跑 |
| checkpoint_ref / feedback_epoch | 仅表示当前有效暂停点与反馈轮次；CAS消费，重复或歧义拒绝；不得仅按时间戳取最近 |
| source_identity_sha256 | 受控数据源配置、投影内容版本及授权范围的身份摘要，不包含密码；验证和实际取数使用同一配置 |

跨 schema 不假定事务：预登记PENDING → 创建原会话 → 核验归属/绑定并变更BOUND。失败留诊断及对账；不确定创建结果不得盲目重试或重新绑定到其他会话。原会话/消息引用须独立运行对账，不能由下方本地反连接SQL检查。静态上游表类型已核对；namespace编码、上游主键与 Graph threadName/threadId 实际映射、消息持久化时机、加密机制及跨库生命周期仍需依赖源码与集成验证。

### 3.2 约束语义与配置版本契约（TD-019）

| 设计对象 | V2.1 裁决 | 必须验证 |
|---|---|---|
| fin_draft_member / fin_snapshot_member | 单一 D/S 内每笔 transaction_id 仅一行，选定唯一 record_version 和分类版本。保留原PK与包含record_version的UK，用于互转两端带版本逻辑引用/索引；不是“每个D/S允许多版本” | 同D/S插入另一版本拒绝；不同D/S可选不同版本；互转版本必须匹配成员 |
| fin_task | graph_namespace/thread_ref 同空或同非空；多条未绑定任务可共存，绑定后唯一；业务幂等键独立，C行锁禁止重复活跃任务 | 多PENDING合法、半空拒绝、相同非空thread冲突、同C并发仅一条成功、同幂等键异参数拒绝 |
| fin_conversation | 保留现有复合UK作为同A查询/潜在引用的候选索引；现有模型并无指向该UK的逻辑引用，不以包含主键为由直接删除 | 检查引用键和EXPLAIN，后续决定索引裁剪 |
| created_at | 32表位于末列，4表非末列，15表没有该列；本次保留V2.0列序，显式字段映射，不依赖 SELECT * 的位置 | P2规范项，未来若重排同步JSON/DDL/字典，不构成正确性阻断 |

配置类型以下为语义映射，不是已冻结枚举；不新增生产种子或 CHECK。应用发布门禁验证 tenant、config_type、code、版本号、body hash 与发布状态；DRAFT/禁用不能作为正式计算输入。已发布 body 不覆盖，退休/撤销只阻止新引用，历史 A/R 保持可追溯；涉及授权/隐私撤销仍以当前权限为准。

| 版本化对象 | 类型候选 | 固定位置 |
|---|---|---|
| 流水解析模板 | TEMPLATE | fin_import_batch.template_version_id |
| 分类字典 | DICT | fin_classification_version.dictionary_version_id |
| 分类规则 | CLASSIFICATION_RULE（待选型） | fin_classification_version.rule_version_id |
| 核验规则 | DQ | fin_dq_run.rule_manifest（版本ID、规则清单、hash） |
| 指标定义/计算器 | METRIC / CALCULATOR | fin_metric_result.definition_version_id；fin_analysis.config_manifest 固定实现版本和规则 |
| 风险规则 | RISK（V0.2） | fin_risk_result.rule_version_id；fin_analysis.config_manifest |
| 报告模板/事实与审核规则 | TEMPLATE / REPORT | fin_report_version.template_version_id、generation_manifest、review_snapshot |

JSON manifest 中的引用由应用层校验，不能用反连接脚本代替。生产配置初始化及枚举校验在第11–12阶段确定；现有 METRIC/DQ/RISK 仅演示占位，不宣称涵盖所有正式配置。

### 3.3 凭证保护与数据库迁移

上游数据源密码、模型 API Key、代理密码必须使用外部秘密引用或认证加密，系统自签 Agent Key 使用单向验证值。禁止将密码加入 fin_query_projection 身份摘要或业务审计。上游表调整、密文长度、迁移兼容期、权限账号与回滚在第11/13/16阶段确定，不在本候选金融 DDL 中擅自修改上游列。迁移账号与运行账号分离，运行账号默认无 DDL 权限；Graph/ChatMemory 自动建表行为需先核对依赖源码及实际空库行为。

## 4. 数据字典（完整候选字段、键、关联）

### `fin_tenant`

机构与隔离根。

| 字段 | SQL 类型与约束 |
|---|---|
| `id` | `BIGINT NOT NULL` |
| `name` | `VARCHAR(200) NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`id`。

### `fin_user`

机构内用户，认证身份由可信提供者解析。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `subject_key` | `VARCHAR(190) NOT NULL` |
| `display_name` | `VARCHAR(120) NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, id`。

唯一键：`tenant_id, subject_key`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id` | `fin_tenant(id)` |

### `fin_role`

机构角色及权限映射（权限码受控）。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `role_code` | `VARCHAR(64) NOT NULL` |
| `permissions` | `JSON NOT NULL` |
| `revision` | `BIGINT NOT NULL DEFAULT 0` |

主键：`tenant_id, id`。

唯一键：`tenant_id, role_code`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id` | `fin_tenant(id)` |

### `fin_user_role`

用户角色分配。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `user_id` | `BIGINT NOT NULL` |
| `role_id` | `BIGINT NOT NULL` |

主键：`tenant_id, user_id, role_id`。

显式索引：`tenant_id, role_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id` | `fin_tenant(id)` |
| `tenant_id, user_id` | `fin_user(tenant_id, id)` |
| `tenant_id, role_id` | `fin_role(tenant_id, id)` |

### `fin_project`

单企业尽调项目；当前主体名称仅供工作区显示。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `project_code` | `VARCHAR(64) NOT NULL` |
| `enterprise_name` | `VARCHAR(200) NOT NULL` |
| `subject_ref` | `VARCHAR(128) NULL` |
| `period_start` | `DATE NOT NULL` |
| `period_end` | `DATE NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `authz_revision` | `BIGINT NOT NULL DEFAULT 0` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, id`。

唯一键：`tenant_id, project_code`。

CHECK：`period_start <= period_end`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id` | `fin_tenant(id)` |

### `fin_project_member`

项目成员和范围授权；机构角色不自动获得流水访问。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `user_id` | `BIGINT NOT NULL` |
| `role_id` | `BIGINT NOT NULL` |
| `scope_policy` | `JSON NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `revision` | `BIGINT NOT NULL DEFAULT 0` |

主键：`tenant_id, project_id, user_id, role_id`。

显式索引：`tenant_id, user_id`；`tenant_id, role_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, user_id` | `fin_user(tenant_id, id)` |
| `tenant_id, role_id` | `fin_role(tenant_id, id)` |

### `fin_config_version`

已发布的模板、字典、计算器配置、风险与报告规则版本。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `config_type` | `VARCHAR(32) NOT NULL` |
| `config_code` | `VARCHAR(64) NOT NULL` |
| `version_no` | `INT NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `body` | `JSON NOT NULL` |
| `body_sha256` | `BINARY(32) NOT NULL` |
| `published_at` | `DATETIME(6) NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, id`。

唯一键：`tenant_id, config_type, config_code, version_no`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id` | `fin_tenant(id)` |

### `fin_account`

稳定账户标识，账户信息版本随快照固定。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `account_match_hmac` | `BINARY(32) NOT NULL` |
| `hmac_key_version` | `INT NOT NULL` |
| `bank_code` | `VARCHAR(64) NOT NULL` |
| `currency` | `CHAR(3) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, bank_code, currency, hmac_key_version, account_match_hmac`。

CHECK：`currency = 'CNY'`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |

### `fin_account_version`

不可变账户资料版本：归属、加密账号、覆盖有效期。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `account_id` | `BIGINT NOT NULL` |
| `version_no` | `INT NOT NULL` |
| `holder_name` | `VARCHAR(200) NOT NULL` |
| `account_cipher` | `VARBINARY(1024) NOT NULL` |
| `key_ref` | `VARCHAR(128) NOT NULL` |
| `active_from` | `DATE NULL` |
| `active_to` | `DATE NULL` |
| `verified` | `TINYINT NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, account_id, version_no`。

CHECK：`active_from IS NULL OR active_to IS NULL OR active_from <= active_to`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, account_id` | `fin_account(tenant_id, project_id, id)` |

### `fin_file`

原件及替换关系，哈希唯一不泄漏跨项目存在性。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `file_group_id` | `BIGINT NOT NULL` |
| `version_no` | `INT NOT NULL` |
| `sha256` | `BINARY(32) NOT NULL` |
| `object_key` | `VARCHAR(512) NOT NULL` |
| `object_version` | `VARCHAR(128) NULL` |
| `original_name` | `VARCHAR(255) NOT NULL` |
| `media_type` | `VARCHAR(100) NOT NULL` |
| `size_bytes` | `BIGINT NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, sha256`；`tenant_id, project_id, file_group_id, version_no`。

CHECK：`size_bytes > 0`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |

### `fin_draft`

可修订草稿头；固定修订号控制并发。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `base_snapshot_id` | `BIGINT NULL` |
| `revision` | `BIGINT NOT NULL DEFAULT 0` |
| `subject_scope` | `JSON NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, base_snapshot_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, base_snapshot_id` | `fin_snapshot(tenant_id, project_id, id)` |

### `fin_import_batch`

导入批次：每次明确模板版本与草稿，记录行数对账。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `file_id` | `BIGINT NOT NULL` |
| `draft_id` | `BIGINT NOT NULL` |
| `template_version_id` | `BIGINT NOT NULL` |
| `request_hash` | `BINARY(32) NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `row_counts` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, request_hash`。

显式索引：`tenant_id, project_id, file_id`；`tenant_id, project_id, draft_id`；`tenant_id, template_version_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, file_id` | `fin_file(tenant_id, project_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, template_version_id` | `fin_config_version(tenant_id, id)` |

### `fin_raw_record`

不可变原始抽取记录，包括失败/排除位置。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `batch_id` | `BIGINT NOT NULL` |
| `location_key` | `VARCHAR(190) NOT NULL` |
| `source_location` | `JSON NOT NULL` |
| `raw_payload_cipher` | `LONGBLOB NOT NULL` |
| `key_ref` | `VARCHAR(128) NOT NULL` |
| `row_status` | `VARCHAR(24) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, batch_id, location_key`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, batch_id` | `fin_import_batch(tenant_id, project_id, id)` |

### `fin_transaction`

稳定交易ID，不以弱指纹自动合并。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `account_id` | `BIGINT NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, account_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, account_id` | `fin_account(tenant_id, project_id, id)` |

### `fin_transaction_version`

不可变标准记录，含有效性与来源。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `transaction_id` | `BIGINT NOT NULL` |
| `version_no` | `INT NOT NULL` |
| `raw_record_id` | `BIGINT NOT NULL` |
| `booking_date` | `DATE NOT NULL` |
| `booking_time` | `TIME(6) NULL` |
| `value_date` | `DATE NULL` |
| `sequence_no` | `VARCHAR(128) NULL` |
| `bank_transaction_no` | `VARCHAR(128) NULL` |
| `direction` | `VARCHAR(3) NOT NULL` |
| `currency` | `CHAR(3) NOT NULL` |
| `amount` | `DECIMAL(20,2) NOT NULL` |
| `balance_after` | `DECIMAL(20,2) NULL` |
| `balance_kind` | `VARCHAR(16) NULL` |
| `counterparty_name_cipher` | `VARBINARY(1024) NULL` |
| `counterparty_account_hmac` | `BINARY(32) NULL` |
| `description_cipher` | `BLOB NULL` |
| `normalized_description_cipher` | `BLOB NULL` |
| `key_ref` | `VARCHAR(128) NULL` |
| `reversal_of_id` | `BIGINT NULL` |
| `duplicate_of_id` | `BIGINT NULL` |
| `validity_status` | `VARCHAR(16) NOT NULL` |
| `correction_reason` | `VARCHAR(500) NULL` |
| `corrected_by` | `BIGINT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, transaction_id, version_no`。

显式索引：`tenant_id, project_id, booking_date, transaction_id, version_no`；`tenant_id, project_id, raw_record_id`；`tenant_id, project_id, reversal_of_id`；`tenant_id, project_id, duplicate_of_id`。

CHECK：`direction IN ('IN','OUT')`；`currency = 'CNY'`；`amount > 0`；`balance_after IS NULL OR balance_kind IS NOT NULL`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, transaction_id` | `fin_transaction(tenant_id, project_id, id)` |
| `tenant_id, project_id, raw_record_id` | `fin_raw_record(tenant_id, project_id, id)` |
| `tenant_id, project_id, reversal_of_id` | `fin_transaction(tenant_id, project_id, id)` |
| `tenant_id, project_id, duplicate_of_id` | `fin_transaction(tenant_id, project_id, id)` |

### `fin_transaction_source`

同一标准版本的其他原始来源，重复确认证据。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `transaction_id` | `BIGINT NOT NULL` |
| `record_version` | `INT NOT NULL` |
| `raw_record_id` | `BIGINT NOT NULL` |
| `source_kind` | `VARCHAR(24) NOT NULL` |

主键：`tenant_id, project_id, transaction_id, record_version, raw_record_id`。

显式索引：`tenant_id, project_id, raw_record_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, transaction_id, record_version` | `fin_transaction_version(tenant_id, project_id, transaction_id, version_no)` |
| `tenant_id, project_id, raw_record_id` | `fin_raw_record(tenant_id, project_id, id)` |

### `fin_classification_version`

不可变分类版本；候选与已确认独立，绑定标准版本。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `transaction_id` | `BIGINT NOT NULL` |
| `record_version` | `INT NOT NULL` |
| `version_no` | `INT NOT NULL` |
| `dictionary_version_id` | `BIGINT NOT NULL` |
| `rule_version_id` | `BIGINT NULL` |
| `cash_flow_type` | `VARCHAR(32) NOT NULL` |
| `purpose_code` | `VARCHAR(64) NOT NULL` |
| `counterparty_type` | `VARCHAR(32) NOT NULL` |
| `relationship_tags` | `JSON NOT NULL` |
| `analysis_tags` | `JSON NOT NULL` |
| `classification_source` | `VARCHAR(24) NOT NULL` |
| `review_status` | `VARCHAR(16) NOT NULL` |
| `evidence` | `JSON NOT NULL` |
| `reason` | `VARCHAR(500) NULL` |
| `reviewed_by` | `BIGINT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, transaction_id, record_version, version_no`。

显式索引：`tenant_id, dictionary_version_id`；`tenant_id, rule_version_id`。

CHECK：`cash_flow_type IN ('OPERATING','INVESTING','FINANCING','INTERNAL_TRANSFER','OTHER','UNKNOWN')`；`review_status IN ('PENDING','CONFIRMED','REJECTED')`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, transaction_id, record_version` | `fin_transaction_version(tenant_id, project_id, transaction_id, version_no)` |
| `tenant_id, dictionary_version_id` | `fin_config_version(tenant_id, id)` |
| `tenant_id, rule_version_id` | `fin_config_version(tenant_id, id)` |

### `fin_entity_version`

对手实体版本：身份归一化与关系确认依据。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `entity_id` | `BIGINT NOT NULL` |
| `version_no` | `INT NOT NULL` |
| `display_name_cipher` | `VARBINARY(1024) NOT NULL` |
| `identity_hmac` | `BINARY(32) NULL` |
| `key_ref` | `VARCHAR(128) NOT NULL` |
| `relationship_tags` | `JSON NOT NULL` |
| `confirmation_status` | `VARCHAR(24) NOT NULL` |
| `evidence` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, entity_id, version_no`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |

### `fin_dq_run`

固定草稿修订号、规则集及核验结果。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `draft_id` | `BIGINT NOT NULL` |
| `draft_revision` | `BIGINT NOT NULL` |
| `rule_manifest` | `JSON NOT NULL` |
| `input_sha256` | `BINARY(32) NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `summary` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, draft_id, draft_revision`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |

### `fin_dq_result`

每规则每对象的执行结果，含通过/不可核验/错误。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `run_id` | `BIGINT NOT NULL` |
| `rule_version_id` | `BIGINT NOT NULL` |
| `subject_key` | `VARCHAR(128) NOT NULL` |
| `outcome` | `VARCHAR(24) NOT NULL` |
| `severity` | `VARCHAR(16) NOT NULL` |
| `actual_expected` | `JSON NOT NULL` |
| `evidence` | `JSON NOT NULL` |
| `limitations` | `JSON NOT NULL` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, run_id, rule_version_id, subject_key`。

显式索引：`tenant_id, rule_version_id`。

CHECK：`outcome IN ('PASS','HIT','NOT_EVALUABLE','ERROR')`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, run_id` | `fin_dq_run(tenant_id, project_id, id)` |
| `tenant_id, rule_version_id` | `fin_config_version(tenant_id, id)` |

### `fin_dq_review`

追加核验复核意见，旧意见不可覆盖。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `dq_result_id` | `BIGINT NOT NULL` |
| `supersedes_id` | `BIGINT NULL` |
| `status` | `VARCHAR(16) NOT NULL` |
| `reviewer_id` | `BIGINT NOT NULL` |
| `opinion` | `VARCHAR(1000) NOT NULL` |
| `evidence` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, dq_result_id, id`；`tenant_id, project_id, supersedes_id`；`tenant_id, reviewer_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, dq_result_id` | `fin_dq_result(tenant_id, project_id, id)` |
| `tenant_id, project_id, supersedes_id` | `fin_dq_review(tenant_id, project_id, id)` |
| `tenant_id, reviewer_id` | `fin_user(tenant_id, id)` |

### `fin_snapshot`

不可变S头，固定DQ运行和资料范围。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `draft_id` | `BIGINT NOT NULL` |
| `draft_revision` | `BIGINT NOT NULL` |
| `dq_run_id` | `BIGINT NOT NULL` |
| `dq_review_manifest` | `JSON NOT NULL` |
| `subject_scope` | `JSON NOT NULL` |
| `manifest_sha256` | `BINARY(32) NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `published_at` | `DATETIME(6) NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, draft_id, draft_revision`。

显式索引：`tenant_id, project_id, dq_run_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, project_id, dq_run_id` | `fin_dq_run(tenant_id, project_id, id)` |

### `fin_draft_account`

draft 账户版本与可信覆盖区间清单。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `draft_id` | `BIGINT NOT NULL` |
| `account_id` | `BIGINT NOT NULL` |
| `account_version` | `INT NOT NULL` |
| `coverage_intervals` | `JSON NOT NULL` |
| `coverage_evidence` | `JSON NOT NULL` |

主键：`tenant_id, project_id, draft_id, account_id`。

显式索引：`tenant_id, project_id, account_id, account_version`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, project_id, account_id, account_version` | `fin_account_version(tenant_id, project_id, account_id, version_no)` |

### `fin_draft_file`

draft 文件及解析批次清单（含排除依据）。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `draft_id` | `BIGINT NOT NULL` |
| `batch_id` | `BIGINT NOT NULL` |
| `included` | `TINYINT NOT NULL` |
| `reason` | `VARCHAR(500) NULL` |

主键：`tenant_id, project_id, draft_id, batch_id`。

显式索引：`tenant_id, project_id, batch_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, project_id, batch_id` | `fin_import_batch(tenant_id, project_id, id)` |

### `fin_draft_member`

draft 交易、标准版本、分类版本及对手版本引用。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `draft_id` | `BIGINT NOT NULL` |
| `transaction_id` | `BIGINT NOT NULL` |
| `record_version` | `INT NOT NULL` |
| `classification_version` | `INT NOT NULL` |
| `entity_id` | `BIGINT NULL` |
| `entity_version` | `INT NULL` |
| `included` | `TINYINT NOT NULL` |
| `reason` | `VARCHAR(500) NULL` |

主键：`tenant_id, project_id, draft_id, transaction_id`。

唯一键：`tenant_id, project_id, draft_id, transaction_id, record_version`。

显式索引：`tenant_id, project_id, transaction_id, record_version, classification_version`；`tenant_id, project_id, entity_id, entity_version`。

CHECK：`(entity_id IS NULL AND entity_version IS NULL) OR (entity_id IS NOT NULL AND entity_version IS NOT NULL)`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, project_id, transaction_id, record_version, classification_version` | `fin_classification_version(tenant_id, project_id, transaction_id, record_version, version_no)` |
| `tenant_id, project_id, entity_id, entity_version` | `fin_entity_version(tenant_id, project_id, entity_id, version_no)` |

### `fin_draft_transfer`

draft 已确认内部互转配对（两端完整引用）。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `draft_id` | `BIGINT NOT NULL` |
| `out_transaction_id` | `BIGINT NOT NULL` |
| `in_transaction_id` | `BIGINT NOT NULL` |
| `out_record_version` | `INT NOT NULL` |
| `in_record_version` | `INT NOT NULL` |
| `confirmed_by` | `BIGINT NOT NULL` |
| `evidence` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, draft_id, out_transaction_id`。

唯一键：`tenant_id, project_id, draft_id, in_transaction_id`。

显式索引：`tenant_id, project_id, draft_id, out_transaction_id, out_record_version`；`tenant_id, project_id, draft_id, in_transaction_id, in_record_version`；`tenant_id, confirmed_by`。

CHECK：`out_transaction_id <> in_transaction_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id, out_transaction_id, out_record_version` | `fin_draft_member(tenant_id, project_id, draft_id, transaction_id, record_version)` |
| `tenant_id, project_id, draft_id, in_transaction_id, in_record_version` | `fin_draft_member(tenant_id, project_id, draft_id, transaction_id, record_version)` |
| `tenant_id, confirmed_by` | `fin_user(tenant_id, id)` |

### `fin_snapshot_account`

snapshot 账户版本与可信覆盖区间清单。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `snapshot_id` | `BIGINT NOT NULL` |
| `account_id` | `BIGINT NOT NULL` |
| `account_version` | `INT NOT NULL` |
| `coverage_intervals` | `JSON NOT NULL` |
| `coverage_evidence` | `JSON NOT NULL` |

主键：`tenant_id, project_id, snapshot_id, account_id`。

显式索引：`tenant_id, project_id, account_id, account_version`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, snapshot_id` | `fin_snapshot(tenant_id, project_id, id)` |
| `tenant_id, project_id, account_id, account_version` | `fin_account_version(tenant_id, project_id, account_id, version_no)` |

### `fin_snapshot_file`

snapshot 文件及解析批次清单（含排除依据）。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `snapshot_id` | `BIGINT NOT NULL` |
| `batch_id` | `BIGINT NOT NULL` |
| `included` | `TINYINT NOT NULL` |
| `reason` | `VARCHAR(500) NULL` |

主键：`tenant_id, project_id, snapshot_id, batch_id`。

显式索引：`tenant_id, project_id, batch_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, snapshot_id` | `fin_snapshot(tenant_id, project_id, id)` |
| `tenant_id, project_id, batch_id` | `fin_import_batch(tenant_id, project_id, id)` |

### `fin_snapshot_member`

snapshot 交易、标准版本、分类版本及对手版本引用。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `snapshot_id` | `BIGINT NOT NULL` |
| `transaction_id` | `BIGINT NOT NULL` |
| `record_version` | `INT NOT NULL` |
| `classification_version` | `INT NOT NULL` |
| `entity_id` | `BIGINT NULL` |
| `entity_version` | `INT NULL` |
| `included` | `TINYINT NOT NULL` |
| `reason` | `VARCHAR(500) NULL` |

主键：`tenant_id, project_id, snapshot_id, transaction_id`。

唯一键：`tenant_id, project_id, snapshot_id, transaction_id, record_version`。

显式索引：`tenant_id, project_id, transaction_id, record_version, classification_version`；`tenant_id, project_id, entity_id, entity_version`。

CHECK：`(entity_id IS NULL AND entity_version IS NULL) OR (entity_id IS NOT NULL AND entity_version IS NOT NULL)`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, snapshot_id` | `fin_snapshot(tenant_id, project_id, id)` |
| `tenant_id, project_id, transaction_id, record_version, classification_version` | `fin_classification_version(tenant_id, project_id, transaction_id, record_version, version_no)` |
| `tenant_id, project_id, entity_id, entity_version` | `fin_entity_version(tenant_id, project_id, entity_id, version_no)` |

### `fin_snapshot_transfer`

snapshot 已确认内部互转配对（两端完整引用）。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `snapshot_id` | `BIGINT NOT NULL` |
| `out_transaction_id` | `BIGINT NOT NULL` |
| `in_transaction_id` | `BIGINT NOT NULL` |
| `out_record_version` | `INT NOT NULL` |
| `in_record_version` | `INT NOT NULL` |
| `confirmed_by` | `BIGINT NOT NULL` |
| `evidence` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, snapshot_id, out_transaction_id`。

唯一键：`tenant_id, project_id, snapshot_id, in_transaction_id`。

显式索引：`tenant_id, project_id, snapshot_id, out_transaction_id, out_record_version`；`tenant_id, project_id, snapshot_id, in_transaction_id, in_record_version`；`tenant_id, confirmed_by`。

CHECK：`out_transaction_id <> in_transaction_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, snapshot_id, out_transaction_id, out_record_version` | `fin_snapshot_member(tenant_id, project_id, snapshot_id, transaction_id, record_version)` |
| `tenant_id, project_id, snapshot_id, in_transaction_id, in_record_version` | `fin_snapshot_member(tenant_id, project_id, snapshot_id, transaction_id, record_version)` |
| `tenant_id, confirmed_by` | `fin_user(tenant_id, id)` |

### `fin_analysis`

A候选，固定S、代数、计算配置、预期结果清单；完成后不可改。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `snapshot_id` | `BIGINT NOT NULL` |
| `generation` | `BIGINT NOT NULL` |
| `config_manifest` | `JSON NOT NULL` |
| `expected_results` | `JSON NOT NULL` |
| `input_sha256` | `BINARY(32) NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `completed_at` | `DATETIME(6) NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, generation`。

显式索引：`tenant_id, project_id, snapshot_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, snapshot_id` | `fin_snapshot(tenant_id, project_id, id)` |

### `fin_project_head`

项目发布指针与分析目标；一项目一行。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `latest_snapshot_id` | `BIGINT NULL` |
| `current_analysis_id` | `BIGINT NULL` |
| `target_generation` | `BIGINT NOT NULL DEFAULT 0` |
| `revision` | `BIGINT NOT NULL DEFAULT 0` |

主键：`tenant_id, project_id`。

显式索引：`tenant_id, project_id, latest_snapshot_id`；`tenant_id, project_id, current_analysis_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, latest_snapshot_id` | `fin_snapshot(tenant_id, project_id, id)` |
| `tenant_id, project_id, current_analysis_id` | `fin_analysis(tenant_id, project_id, id)` |

### `fin_analysis_scope`

不可变分析范围：账户/期间/口径/维度/权限策略摘要。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `scope_sha256` | `BINARY(32) NOT NULL` |
| `scope_kind` | `VARCHAR(16) NOT NULL` |
| `period_start` | `DATE NOT NULL` |
| `period_end` | `DATE NOT NULL` |
| `scope_json` | `JSON NOT NULL` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, analysis_id, scope_sha256`；`tenant_id, project_id, analysis_id, id`。

CHECK：`period_start <= period_end`；`scope_kind IN ('GROSS','CONSOLIDATED')`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id` | `fin_analysis(tenant_id, project_id, id)` |

### `fin_evidence_set`

证据清单或可复现查询规范，绑定A与范围。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `scope_id` | `BIGINT NOT NULL` |
| `kind` | `VARCHAR(24) NOT NULL` |
| `spec_json` | `JSON NOT NULL` |
| `manifest_sha256` | `BINARY(32) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, analysis_id, scope_id, id`；`tenant_id, project_id, analysis_id, id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id, scope_id` | `fin_analysis_scope(tenant_id, project_id, analysis_id, id)` |

### `fin_evidence_member`

显式参与/排除/配对证据，固定标准版本。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `evidence_id` | `BIGINT NOT NULL` |
| `transaction_id` | `BIGINT NOT NULL` |
| `record_version` | `INT NOT NULL` |
| `member_role` | `VARCHAR(24) NOT NULL` |
| `reason` | `VARCHAR(500) NULL` |

主键：`tenant_id, project_id, evidence_id, transaction_id, record_version, member_role`。

显式索引：`tenant_id, project_id, transaction_id, record_version`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, evidence_id` | `fin_evidence_set(tenant_id, project_id, id)` |
| `tenant_id, project_id, transaction_id, record_version` | `fin_transaction_version(tenant_id, project_id, transaction_id, version_no)` |

### `fin_metric_result`

固定指标结果，数值或序列及局限；同A/范围/指标唯一。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `scope_id` | `BIGINT NOT NULL` |
| `metric_code` | `CHAR(4) NOT NULL` |
| `definition_version_id` | `BIGINT NOT NULL` |
| `calculator_version` | `VARCHAR(64) NOT NULL` |
| `value_decimal` | `DECIMAL(38,16) NULL` |
| `value_json` | `JSON NULL` |
| `unit` | `VARCHAR(16) NOT NULL` |
| `result_status` | `VARCHAR(16) NOT NULL` |
| `limitations` | `JSON NOT NULL` |
| `numerator` | `DECIMAL(38,16) NULL` |
| `denominator` | `DECIMAL(38,16) NULL` |
| `evidence_id` | `BIGINT NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, analysis_id, scope_id, metric_code`；`tenant_id, project_id, analysis_id, id`。

显式索引：`tenant_id, project_id, analysis_id, scope_id, evidence_id`；`tenant_id, definition_version_id`。

CHECK：`result_status IN ('OK','PARTIAL','NA')`；`result_status <> 'NA' OR (value_decimal IS NULL AND value_json IS NULL)`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id, scope_id, evidence_id` | `fin_evidence_set(tenant_id, project_id, analysis_id, scope_id, id)` |
| `tenant_id, definition_version_id` | `fin_config_version(tenant_id, id)` |

### `fin_risk_result`

每规则每范围对象一次执行，质量根因单独映射。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `scope_id` | `BIGINT NOT NULL` |
| `rule_version_id` | `BIGINT NOT NULL` |
| `subject_key` | `VARCHAR(128) NOT NULL` |
| `outcome` | `VARCHAR(24) NOT NULL` |
| `actual_parameters` | `JSON NOT NULL` |
| `limitations` | `JSON NOT NULL` |
| `evidence_id` | `BIGINT NOT NULL` |
| `dq_result_id` | `BIGINT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, analysis_id, scope_id, rule_version_id, subject_key`；`tenant_id, project_id, analysis_id, id`。

显式索引：`tenant_id, project_id, analysis_id, scope_id, evidence_id`；`tenant_id, project_id, dq_result_id`；`tenant_id, rule_version_id`。

CHECK：`outcome IN ('HIT','NOT_HIT','NOT_EVALUABLE','ERROR')`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id, scope_id, evidence_id` | `fin_evidence_set(tenant_id, project_id, analysis_id, scope_id, id)` |
| `tenant_id, rule_version_id` | `fin_config_version(tenant_id, id)` |
| `tenant_id, project_id, dq_result_id` | `fin_dq_result(tenant_id, project_id, id)` |

### `fin_risk_review`

人工确认/排除风险线索，独立于A结果。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `risk_result_id` | `BIGINT NOT NULL` |
| `reviewer_id` | `BIGINT NOT NULL` |
| `status` | `VARCHAR(16) NOT NULL` |
| `opinion` | `VARCHAR(1000) NOT NULL` |
| `evidence` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, risk_result_id, id`；`tenant_id, reviewer_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, risk_result_id` | `fin_risk_result(tenant_id, project_id, id)` |
| `tenant_id, reviewer_id` | `fin_user(tenant_id, id)` |

### `fin_task`

持久化业务任务与Graph运行绑定：幂等、租约、fencing、固定输入、恢复轮次。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `task_type` | `VARCHAR(32) NOT NULL` |
| `idempotency_key` | `BINARY(32) NOT NULL` |
| `request_sha256` | `BINARY(32) NOT NULL` |
| `input_manifest` | `JSON NOT NULL` |
| `analysis_id` | `BIGINT NULL` |
| `draft_id` | `BIGINT NULL` |
| `actor_id` | `BIGINT NOT NULL` |
| `authz_revision` | `BIGINT NOT NULL` |
| `target_generation` | `BIGINT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `attempt` | `INT NOT NULL DEFAULT 0` |
| `max_attempts` | `INT NOT NULL` |
| `next_run_at` | `DATETIME(6) NOT NULL` |
| `lease_until` | `DATETIME(6) NULL` |
| `lease_owner` | `VARCHAR(128) NULL` |
| `fencing_token` | `BIGINT NOT NULL DEFAULT 0` |
| `cancel_requested` | `TINYINT NOT NULL DEFAULT 0` |
| `checkpoint_ref` | `VARCHAR(255) NULL` |
| `step_code` | `VARCHAR(64) NULL` |
| `processed` | `BIGINT NOT NULL DEFAULT 0` |
| `total` | `BIGINT NULL` |
| `last_event_seq` | `BIGINT NOT NULL DEFAULT 0` |
| `result_ref` | `VARCHAR(128) NULL` |
| `error_code` | `VARCHAR(64) NULL` |
| `error_summary` | `VARCHAR(500) NULL` |
| `trace_id` | `VARCHAR(64) NOT NULL` |
| `started_at` | `DATETIME(6) NULL` |
| `finished_at` | `DATETIME(6) NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |
| `conversation_id` | `BIGINT NULL` |
| `graph_namespace` | `VARBINARY(64) NULL` |
| `graph_thread_ref` | `VARBINARY(190) NULL` |
| `feedback_epoch` | `BIGINT NOT NULL DEFAULT 0` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, task_type, idempotency_key`；`graph_namespace, graph_thread_ref`。

显式索引：`status, next_run_at, tenant_id, project_id, id`；`status, lease_until, tenant_id, project_id, id`；`tenant_id, project_id, analysis_id`；`tenant_id, project_id, draft_id`；`tenant_id, actor_id`；`tenant_id, project_id, conversation_id, status`。

CHECK：`max_attempts > 0`；`attempt >= 0`；`status IN ('PENDING','RUNNING','WAITING_REVIEW','SUCCEEDED','FAILED','CANCELLED')`；`(graph_namespace IS NULL AND graph_thread_ref IS NULL) OR (graph_namespace IS NOT NULL AND graph_thread_ref IS NOT NULL AND conversation_id IS NOT NULL)`；`feedback_epoch >= 0`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id` | `fin_analysis(tenant_id, project_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, actor_id` | `fin_user(tenant_id, id)` |
| `tenant_id, project_id, conversation_id` | `fin_conversation(tenant_id, project_id, id)` |

### `fin_task_step`

步骤级幂等产物与执行记录。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `task_id` | `BIGINT NOT NULL` |
| `step_key` | `VARCHAR(128) NOT NULL` |
| `input_sha256` | `BINARY(32) NOT NULL` |
| `fencing_token` | `BIGINT NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `output_ref` | `VARCHAR(255) NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, task_id, step_key`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, task_id` | `fin_task(tenant_id, project_id, id)` |

### `fin_task_event`

可重放SSE事件，递增序号。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `task_id` | `BIGINT NOT NULL` |
| `seq` | `BIGINT NOT NULL` |
| `event_type` | `VARCHAR(40) NOT NULL` |
| `payload` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, task_id, seq`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, task_id` | `fin_task(tenant_id, project_id, id)` |

### `fin_conversation`

金融会话绑定：固定A、权限、上游会话引用；不保存上游标题或正文。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `owner_id` | `BIGINT NOT NULL` |
| `parent_id` | `BIGINT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |
| `upstream_namespace` | `VARBINARY(64) NOT NULL` |
| `upstream_session_ref` | `VARBINARY(190) NULL` |
| `upstream_agent_ref` | `VARBINARY(190) NOT NULL` |
| `binding_status` | `VARCHAR(24) NOT NULL` |
| `authz_revision` | `BIGINT NOT NULL` |
| `updated_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, analysis_id, id`；`upstream_namespace, upstream_session_ref`。

显式索引：`tenant_id, project_id, parent_id`；`tenant_id, owner_id`。

CHECK：`binding_status IN ('PENDING','BOUND','FAILED','REVOKED')`；`binding_status <> 'BOUND' OR upstream_session_ref IS NOT NULL`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id` | `fin_analysis(tenant_id, project_id, id)` |
| `tenant_id, project_id, parent_id` | `fin_conversation(tenant_id, project_id, id)` |
| `tenant_id, owner_id` | `fin_user(tenant_id, id)` |

### `fin_message`

金融消息证据索引：上游消息引用、摘要哈希、固定A的结构化结果引用；不重复保存消息正文。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `conversation_id` | `BIGINT NOT NULL` |
| `seq` | `BIGINT NOT NULL` |
| `task_id` | `BIGINT NULL` |
| `references_json` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |
| `upstream_message_ref` | `VARBINARY(190) NOT NULL` |
| `content_sha256` | `BINARY(32) NOT NULL` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, conversation_id, seq`；`tenant_id, project_id, conversation_id, upstream_message_ref`。

显式索引：`tenant_id, project_id, task_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, conversation_id` | `fin_conversation(tenant_id, project_id, id)` |
| `tenant_id, project_id, task_id` | `fin_task(tenant_id, project_id, id)` |

### `fin_tool_execution`

工具调用审计，记录脱敏参数和结果引用。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `task_id` | `BIGINT NOT NULL` |
| `call_key` | `VARCHAR(128) NOT NULL` |
| `tool_code` | `VARCHAR(64) NOT NULL` |
| `input_digest` | `BINARY(32) NOT NULL` |
| `result_refs` | `JSON NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `elapsed_ms` | `BIGINT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, task_id, call_key`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, task_id` | `fin_task(tenant_id, project_id, id)` |

### `fin_query_projection`

固定A/授权范围的只读投影及上游数据源绑定，不存秘密凭证或真实明细。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `scope_id` | `BIGINT NOT NULL` |
| `policy_sha256` | `BINARY(32) NOT NULL` |
| `authz_revision` | `BIGINT NOT NULL` |
| `dataset_ref` | `VARCHAR(255) NOT NULL` |
| `credential_ref` | `VARCHAR(255) NOT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `expires_at` | `DATETIME(6) NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |
| `upstream_namespace` | `VARBINARY(64) NULL` |
| `upstream_datasource_ref` | `VARBINARY(190) NULL` |
| `source_identity_sha256` | `BINARY(32) NULL` |

主键：`tenant_id, project_id, id`。

唯一键：`upstream_namespace, upstream_datasource_ref`。

显式索引：`tenant_id, project_id, analysis_id, scope_id, policy_sha256`。

CHECK：`(upstream_namespace IS NULL AND upstream_datasource_ref IS NULL AND source_identity_sha256 IS NULL) OR (upstream_namespace IS NOT NULL AND upstream_datasource_ref IS NOT NULL AND source_identity_sha256 IS NOT NULL)`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id, scope_id` | `fin_analysis_scope(tenant_id, project_id, analysis_id, id)` |

### `fin_report`

稳定报告标识。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `title` | `VARCHAR(200) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |

### `fin_report_version`

不可变报告内容修订；审批状态单独流转。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `report_id` | `BIGINT NOT NULL` |
| `version_no` | `INT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `template_version_id` | `BIGINT NOT NULL` |
| `author_id` | `BIGINT NOT NULL` |
| `submitted_by` | `BIGINT NULL` |
| `status` | `VARCHAR(24) NOT NULL` |
| `revision` | `BIGINT NOT NULL DEFAULT 0` |
| `content_cipher` | `LONGBLOB NOT NULL` |
| `key_ref` | `VARCHAR(128) NOT NULL` |
| `content_sha256` | `BINARY(32) NOT NULL` |
| `generation_manifest` | `JSON NOT NULL` |
| `review_snapshot` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, report_id, version_no`。

唯一键：`tenant_id, project_id, analysis_id, report_id, version_no`。

显式索引：`tenant_id, template_version_id`；`tenant_id, author_id`；`tenant_id, submitted_by`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, report_id` | `fin_report(tenant_id, project_id, id)` |
| `tenant_id, project_id, analysis_id` | `fin_analysis(tenant_id, project_id, id)` |
| `tenant_id, template_version_id` | `fin_config_version(tenant_id, id)` |
| `tenant_id, author_id` | `fin_user(tenant_id, id)` |
| `tenant_id, submitted_by` | `fin_user(tenant_id, id)` |

### `fin_report_metric_ref`

报告章节引用同A指标，禁止跨分析版本拼接。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `report_id` | `BIGINT NOT NULL` |
| `report_version` | `INT NOT NULL` |
| `section_code` | `VARCHAR(64) NOT NULL` |
| `metric_result_id` | `BIGINT NOT NULL` |

主键：`tenant_id, project_id, report_id, report_version, section_code, metric_result_id`。

显式索引：`tenant_id, project_id, analysis_id, report_id, report_version`；`tenant_id, project_id, analysis_id, metric_result_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id, report_id, report_version` | `fin_report_version(tenant_id, project_id, analysis_id, report_id, version_no)` |
| `tenant_id, project_id, analysis_id, metric_result_id` | `fin_metric_result(tenant_id, project_id, analysis_id, id)` |

### `fin_report_action`

提交、退回、审批、发布的追加记录。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `report_id` | `BIGINT NOT NULL` |
| `report_version` | `INT NOT NULL` |
| `actor_id` | `BIGINT NOT NULL` |
| `action_code` | `VARCHAR(24) NOT NULL` |
| `from_status` | `VARCHAR(24) NOT NULL` |
| `to_status` | `VARCHAR(24) NOT NULL` |
| `opinion` | `VARCHAR(1000) NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, report_id, report_version, id`；`tenant_id, actor_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, report_id, report_version` | `fin_report_version(tenant_id, project_id, report_id, version_no)` |
| `tenant_id, actor_id` | `fin_user(tenant_id, id)` |

### `fin_report_artifact`

授权导出产物元信息，不作为公开链接。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `report_id` | `BIGINT NOT NULL` |
| `report_version` | `INT NOT NULL` |
| `exported_by` | `BIGINT NOT NULL` |
| `format_code` | `VARCHAR(16) NOT NULL` |
| `object_key` | `VARCHAR(512) NOT NULL` |
| `sha256` | `BINARY(32) NOT NULL` |
| `policy_sha256` | `BINARY(32) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, report_id, report_version`；`tenant_id, exported_by`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, report_id, report_version` | `fin_report_version(tenant_id, project_id, report_id, version_no)` |
| `tenant_id, exported_by` | `fin_user(tenant_id, id)` |

### `fin_audit_event`

追加审计：权限、修订、外发、导出等；支持机构级事件。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NULL` |
| `actor_id` | `BIGINT NULL` |
| `action_code` | `VARCHAR(64) NOT NULL` |
| `object_ref` | `VARCHAR(128) NULL` |
| `trace_id` | `VARCHAR(64) NOT NULL` |
| `details_redacted` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, id`。

显式索引：`tenant_id, project_id, created_at, id`；`tenant_id, actor_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id` | `fin_tenant(id)` |
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, actor_id` | `fin_user(tenant_id, id)` |

## 5. JSON结构及应用校验

| 字段 | 逻辑契约 |
|---|---|
| dq_review_manifest | 发布时纳入的DQ复核ID及哈希，须属于固定DQ run；不读取后续意见 |
| subject_scope | 主体显示名/身份引用、期间、币种、选择范围、业务时区；S固化 |
| coverage_intervals / evidence | 闭区间、覆盖结论、资料引用；不从交易首尾推断 |
| config_manifest | 配置ID、类型、版本、哈希、计算器构建版本；已发布项才可入A |
| expected_results | scopeHash、metricCode及definitionId、ruleId及预期执行对象/规则运行清单；每启用规则/范围至少保留一个稳定的运行汇总对象（如 RULE_SUMMARY），包括无命中、不可评估、命中数量及完整性；禁止以空命中冒充规则成功 |
| scope_json | 固定账户、日期、筛选、口径及授权策略摘要；规范化后计算哈希 |
| evidence.spec_json | A/S、查询规范、计算器版本、分子/分母、覆盖、清单哈希、可重放排序；不保存任意可执行SQL |
| source_location | 文件类型、sheet/行或页/区域；实际文件版本由批次确定 |
| references_json / result_refs | 结构化指标/风险/证据标识，验证同A且授权；消息索引不保存聊天正文 |
| input_manifest | 输入S/D revision/A、配置、授权上下文及规范化参数 |
| review_snapshot | 报告生成时纳入的复核版本与理由，后续意见不回写 |

JSON中敏感原文不得明文存放；需要时单独加密或用授权引用。哈希按明确规范化方式生成；ID列表排序、十进制字符串、日期与字符编码须在详细设计冻结。原件哈希不等同匿名化。账号匹配HMAC使用机构密钥，支持轮换与迁移；不能只凭尾号或名称归并。

## 6. 查询、容量及保留

| 查询 | 索引与策略 |
|---|---|
| 快照交易分页 | 先由S成员固定记录版本，再连接标准记录；稳定排序 booking_date、transaction_id；使用游标，禁止从最新记录表替换历史版本 |
| 导入去重 | 项目SHA256唯一；强银行编号按账户核验，弱指纹候选；不可直接设全局交易号唯一 |
| 任务扫描 | status/next_run_at 及 status/lease_until 全局索引，仅内部worker；领取后逐任务复核权限 |
| 指标查找 | A/scope/metric唯一键；风险规则/对象唯一键 |
| 证据 | 证据集主键及成员主键分页；大聚合优先重放查询规范 |
| 报告历史 | report_id/version_no 定位不可变正文及引用 |

以下沿用V1.0粗估，不包含新增候选索引的影响，需重新实测。以10万笔/项目、每S全量引用10万成员估算：若成员行含索引平均约150–300字节（粗估，不含页填充、其他表及日志），每S约15–30 MB，10个S约150–300 MB；实际取决于 InnoDB 页和索引，须用测试数据测量。原件不重复复制；证据仅复杂匹配物化，简单聚合使用可重放规范。若全量成员成本超标，后续评估差量引用或压缩，必须维持历史可复现。

数据保留期限、合法删除、备份RPO/RTO待评审。删除应遵循依赖顺序，经授权清理对象、缓存、索引、投影、报告及备份到期策略，保留最小合法审计；不得以历史不可变为由永久保存敏感数据。

## 7. DDL与种子目录

- [01-schema-candidate.sql](sql/01-schema-candidate.sql)：完整候选表结构。
- [02-dictionary-catalog-demo.sql](sql/02-dictionary-catalog-demo.sql)：仅模拟租户、40指标/14核验/16风险的编号占位，全部 DRAFT/禁用，未包含可执行公式或发布规则。
- [schema-model.json](schema-model.json)：机器可读模型，`fk` 均为空，`logical_references` 保留138项逻辑关系，`ix` 为候选显式索引。
- [03-logical-reference-audit.sql](sql/03-logical-reference-audit.sql)：138项只读孤立引用计数检查，要求51表齐全。
- [04-v01-logical-reference-audit-candidate.sql](sql/04-v01-logical-reference-audit-candidate.sql)：仅45表方案的候选只读核对，过滤涉及V0.2表的引用并额外检查两张成员表 entity 字段为空；非生产执行脚本。

禁止在实际上游或生产库直接执行；第11阶段核查上游完整DDL、冲突、许可证、迁移工具与数据库版本后，拆分正式迁移并执行 Testcontainers/MySQL 集成测试。

## 参考基线

- PRD V1.0：F01–F12、AC01–AC12。
- Functional-Specification-V1.0：108项功能与版本交付边界。
- Interaction-Design-V1.0：工作区、版本联动与审批。
- Phase07：Transaction-Standard、Transaction-Classification、Data-Quality-Rules、Financial-Metrics、Risk-Rules、Due-Diligence-Report V1.0。
- System-Architecture-V2.1：ADR-01–09，第6、7、10、11、12节及 A01–A03 待决策项。

本次候选 DDL 与字典经过静态键/引用校验，未在 MySQL 建表或运行迁移；不声明生产可用。
