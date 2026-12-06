---
title: Gorson-DataAgent 数据库总体与物理模型设计
type: database-design
topic: 企业智能流水分析与现金流尽调
status: 待评审
created: 2026-12-03
version: '1.1'
updated: 2026-12-04
phase: '09'
tags: [DataAgent, 金融科技, 领域模型, 数据架构]
---

# Gorson-DataAgent 数据库总体与物理模型设计 V1.1

> 第09阶段 · 设计评审稿。依据已认可 PRD、修复后的功能清单（57/38/13，共108项）、第06阶段交互设计、第07阶段六份业务规范和第08阶段 HLD 原文件。V1.1 根据用户确认新增 ADR-09：自研 fin_ 表不设置物理外键；保留 V1.0 的业务关联与版本设计。第07/08阶段仍待评审；未审查 DataAgent 源码、未锁定依赖版本。

## 1. 设计原则

业务表使用 `fin_` 前缀，与官方 DataAgent 表分离。候选 MySQL 8（CHECK 强制执行要求 8.0.16+），InnoDB、utf8mb4。DDL 不创建库、不删除表、不修改现有上游表；仅在空白设计库验证。应用分配正 BIGINT ID（生成器待第11阶段确定），版本序号在聚合锁/乐观版本控制下递增。无外部业务唯一号依赖全局自增。业务时间用 DATE/TIME，审计 DATETIME(6) 统一UTC连接时区；原始时区证据留在原始数据中。金额 DECIMAL(20,2)，指标中间值 DECIMAL(38,16) 为候选持久化精度，计算使用 BigDecimal；溢出报错，显示舍入按07-04。

所有项目级表以 `(tenant_id, project_id, …)` 为主键及逻辑关联键。机构级表以 tenant_id 为前导键。ADR-09（2026-12-04 用户确认）：51张自研业务表均不建立物理外键；137项关联仍作为业务契约，包括可空的草稿基准快照引用。保留原主键、唯一键、CHECK、NOT NULL 与显式索引。新增 57 项候选普通索引覆盖原外键可能依赖的隐式索引前缀，复用已有索引并消除可覆盖的重复前缀；不强制所有逻辑关联在最终上线时单独建索引，待第11、16阶段按 EXPLAIN、写入吞吐和索引大小裁剪。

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

![ER-00 数据库总体关系（分域）](diagrams/ER-00.svg)

[绘图源文件](diagrams/ER-00.dot) · [SVG](diagrams/ER-00.svg)

## 2. 分域 ER 图

图中箭头从被引用表指向引用表，全部表示逻辑关联，不代表数据库物理约束。1:N 为最大关系概览（部分逻辑关联可空，1:1头指针及唯一键以DDL为准）；仅显示部分字段，省略重复的项目归属与用户关联以减少拥挤。完整逻辑关联、键序以下文和 schema-model.json 为准。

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

## 3. 表清单与版本交付

| 表 | 领域 | 首次需要 | 职责 |
|---|---|---|---|
| `fin_tenant` | 授权 | V0.1 | 机构与隔离根 |
| `fin_user` | 授权 | V0.1 | 机构内用户，认证身份由可信提供者解析 |
| `fin_role` | 授权 | V0.1 | 机构角色及权限映射（权限码受控） |
| `fin_user_role` | 授权 | V0.1 | 用户角色分配 |
| `fin_project` | 授权 | V0.1 | 单企业尽调项目；当前主体名称仅供工作区显示 |
| `fin_project_member` | 授权 | V0.1 | 项目成员和范围授权；机构角色不自动获得流水访问 |
| `fin_config_version` | 配置 | V0.1 | 已发布的模板、字典、计算器配置、风险与报告规则版本 |
| `fin_account` | 流水 | V0.1 | 稳定账户标识，账户信息版本随快照固定 |
| `fin_account_version` | 流水 | V0.1 | 不可变账户资料版本：归属、加密账号、覆盖有效期 |
| `fin_file` | 流水 | V0.1 | 原件及替换关系，哈希唯一不泄漏跨项目存在性 |
| `fin_draft` | 版本 | V0.1 | 可修订草稿头；固定修订号控制并发 |
| `fin_import_batch` | 流水 | V0.1 | 导入批次：每次明确模板版本与草稿，记录行数对账 |
| `fin_raw_record` | 流水 | V0.1 | 不可变原始抽取记录，包括失败/排除位置 |
| `fin_transaction` | 流水 | V0.1 | 稳定交易ID，不以弱指纹自动合并 |
| `fin_transaction_version` | 流水 | V0.1 | 不可变标准记录，含有效性与来源 |
| `fin_transaction_source` | 流水 | V0.1 | 同一标准版本的其他原始来源，重复确认证据 |
| `fin_classification_version` | 分类 | V0.1 | 不可变分类版本；候选与已确认独立，绑定标准版本 |
| `fin_entity_version` | 关系 | V0.2 | 对手实体版本：身份归一化与关系确认依据 |
| `fin_dq_run` | 核验 | V0.1 | 固定草稿修订号、规则集及核验结果 |
| `fin_dq_result` | 核验 | V0.1 | 每规则每对象的执行结果，含通过/不可核验/错误 |
| `fin_dq_review` | 核验 | V0.1 | 追加核验复核意见，旧意见不可覆盖 |
| `fin_snapshot` | 版本 | V0.1 | 不可变S头，固定DQ运行和资料范围 |
| `fin_draft_account` | 版本 | V0.1 | draft 账户版本与可信覆盖区间清单 |
| `fin_draft_file` | 版本 | V0.1 | draft 文件及解析批次清单（含排除依据） |
| `fin_draft_member` | 版本 | V0.1 | draft 交易、标准版本、分类版本及对手版本引用 |
| `fin_draft_transfer` | 关系 | V0.2 | draft 已确认内部互转配对（两端完整引用） |
| `fin_snapshot_account` | 版本 | V0.1 | snapshot 账户版本与可信覆盖区间清单 |
| `fin_snapshot_file` | 版本 | V0.1 | snapshot 文件及解析批次清单（含排除依据） |
| `fin_snapshot_member` | 版本 | V0.1 | snapshot 交易、标准版本、分类版本及对手版本引用 |
| `fin_snapshot_transfer` | 关系 | V0.2 | snapshot 已确认内部互转配对（两端完整引用） |
| `fin_analysis` | 分析 | V0.1 | A候选，固定S、代数、计算配置、预期结果清单；完成后不可改 |
| `fin_project_head` | 版本 | V0.1 | 项目发布指针与分析目标；一项目一行 |
| `fin_analysis_scope` | 分析 | V0.1 | 不可变分析范围：账户/期间/口径/维度/权限策略摘要 |
| `fin_evidence_set` | 分析 | V0.1 | 证据清单或可复现查询规范，绑定A与范围 |
| `fin_evidence_member` | 分析 | V0.1 | 显式参与/排除/配对证据，固定标准版本 |
| `fin_metric_result` | 分析 | V0.1 | 固定指标结果，数值或序列及局限；同A/范围/指标唯一 |
| `fin_risk_result` | 风险 | V0.2 | 每规则每范围对象一次执行，质量根因单独映射 |
| `fin_risk_review` | 风险 | V0.2 | 人工确认/排除风险线索，独立于A结果 |
| `fin_task` | 任务 | V0.1 | 持久化任务：幂等、租约、fencing、输入固定 |
| `fin_task_step` | 任务 | V0.1 | 步骤级幂等产物与执行记录 |
| `fin_task_event` | 任务 | V0.1 | 可重放SSE事件，递增序号 |
| `fin_conversation` | Agent | V0.1 | 会话固定A；换版创建新分支 |
| `fin_message` | Agent | V0.1 | 授权会话消息与结构化引用，敏感内容加密 |
| `fin_tool_execution` | Agent | V0.1 | 工具调用审计，记录脱敏参数和结果引用 |
| `fin_query_projection` | Agent | V0.2 | 只读分析投影元数据；不存凭证或真实明细 |
| `fin_report` | 报告 | V0.1 | 稳定报告标识 |
| `fin_report_version` | 报告 | V0.1 | 不可变报告内容修订；审批状态单独流转 |
| `fin_report_metric_ref` | 报告 | V0.1 | 报告章节引用同A指标，禁止跨分析版本拼接 |
| `fin_report_action` | 报告 | V0.1 | 提交、退回、审批、发布的追加记录 |
| `fin_report_artifact` | 报告 | V0.1 | 授权导出产物元信息，不作为公开链接 |
| `fin_audit_event` | 治理 | V0.1 | 追加审计：权限、修订、外发、导出等；支持机构级事件 |

本DDL包含V0.1和V0.2候选结构。V0.1若保留跨版本可空对手引用，需要预建其被引用表但不启用V0.2功能。第11阶段再拆实际迁移版本。配置表统一承载模板、字典、指标、风险和报告版本；正文结构不是任意SQL或脚本。配置发布必须验证类型、code及内容，禁止已发布正文覆盖。

## 4. 数据字典（字段、约束、索引）

字段、索引与逻辑关联以 schema-model.json 为统一模型；下方逻辑关联表不是 DDL 外键定义。NOT NULL 为物理约束，并不表示草稿原始行必定具备该字段；无法标准化的行只留 RawRecord 与核验事项，不能写伪造的标准记录。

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

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id` | `fin_tenant(id)` |

CHECK：`period_start <= period_end`。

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

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |

CHECK：`currency = 'CNY'`。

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

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, account_id` | `fin_account(tenant_id, project_id, id)` |

CHECK：`active_from IS NULL OR active_to IS NULL OR active_from <= active_to`。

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

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |

CHECK：`size_bytes > 0`。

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

显式索引：`tenant_id, project_id, file_id`；`tenant_id, project_id, draft_id`；`tenant_id, template_version_id`。

唯一键：`tenant_id, project_id, request_hash`。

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

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, transaction_id` | `fin_transaction(tenant_id, project_id, id)` |
| `tenant_id, project_id, raw_record_id` | `fin_raw_record(tenant_id, project_id, id)` |
| `tenant_id, project_id, reversal_of_id` | `fin_transaction(tenant_id, project_id, id)` |
| `tenant_id, project_id, duplicate_of_id` | `fin_transaction(tenant_id, project_id, id)` |

CHECK：`direction IN ('IN','OUT')`；`currency = 'CNY'`；`amount > 0`；`balance_after IS NULL OR balance_kind IS NOT NULL`。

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

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, transaction_id, record_version` | `fin_transaction_version(tenant_id, project_id, transaction_id, version_no)` |
| `tenant_id, dictionary_version_id` | `fin_config_version(tenant_id, id)` |
| `tenant_id, rule_version_id` | `fin_config_version(tenant_id, id)` |

CHECK：`cash_flow_type IN ('OPERATING','INVESTING','FINANCING','INTERNAL_TRANSFER','OTHER','UNKNOWN')`；`review_status IN ('PENDING','CONFIRMED','REJECTED')`。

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

显式索引：`tenant_id, rule_version_id`。

唯一键：`tenant_id, project_id, run_id, rule_version_id, subject_key`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, run_id` | `fin_dq_run(tenant_id, project_id, id)` |
| `tenant_id, rule_version_id` | `fin_config_version(tenant_id, id)` |

CHECK：`outcome IN ('PASS','HIT','NOT_EVALUABLE','ERROR')`。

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

显式索引：`tenant_id, project_id, dq_run_id`。

唯一键：`tenant_id, project_id, draft_id, draft_revision`。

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

显式索引：`tenant_id, project_id, transaction_id, record_version, classification_version`；`tenant_id, project_id, entity_id, entity_version`。

唯一键：`tenant_id, project_id, draft_id, transaction_id, record_version`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, project_id, transaction_id, record_version, classification_version` | `fin_classification_version(tenant_id, project_id, transaction_id, record_version, version_no)` |
| `tenant_id, project_id, entity_id, entity_version` | `fin_entity_version(tenant_id, project_id, entity_id, version_no)` |

CHECK：`(entity_id IS NULL AND entity_version IS NULL) OR (entity_id IS NOT NULL AND entity_version IS NOT NULL)`。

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

显式索引：`tenant_id, project_id, draft_id, out_transaction_id, out_record_version`；`tenant_id, project_id, draft_id, in_transaction_id, in_record_version`；`tenant_id, confirmed_by`。

唯一键：`tenant_id, project_id, draft_id, in_transaction_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, draft_id, out_transaction_id, out_record_version` | `fin_draft_member(tenant_id, project_id, draft_id, transaction_id, record_version)` |
| `tenant_id, project_id, draft_id, in_transaction_id, in_record_version` | `fin_draft_member(tenant_id, project_id, draft_id, transaction_id, record_version)` |
| `tenant_id, confirmed_by` | `fin_user(tenant_id, id)` |

CHECK：`out_transaction_id <> in_transaction_id`。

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

显式索引：`tenant_id, project_id, transaction_id, record_version, classification_version`；`tenant_id, project_id, entity_id, entity_version`。

唯一键：`tenant_id, project_id, snapshot_id, transaction_id, record_version`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, snapshot_id` | `fin_snapshot(tenant_id, project_id, id)` |
| `tenant_id, project_id, transaction_id, record_version, classification_version` | `fin_classification_version(tenant_id, project_id, transaction_id, record_version, version_no)` |
| `tenant_id, project_id, entity_id, entity_version` | `fin_entity_version(tenant_id, project_id, entity_id, version_no)` |

CHECK：`(entity_id IS NULL AND entity_version IS NULL) OR (entity_id IS NOT NULL AND entity_version IS NOT NULL)`。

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

显式索引：`tenant_id, project_id, snapshot_id, out_transaction_id, out_record_version`；`tenant_id, project_id, snapshot_id, in_transaction_id, in_record_version`；`tenant_id, confirmed_by`。

唯一键：`tenant_id, project_id, snapshot_id, in_transaction_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, snapshot_id, out_transaction_id, out_record_version` | `fin_snapshot_member(tenant_id, project_id, snapshot_id, transaction_id, record_version)` |
| `tenant_id, project_id, snapshot_id, in_transaction_id, in_record_version` | `fin_snapshot_member(tenant_id, project_id, snapshot_id, transaction_id, record_version)` |
| `tenant_id, confirmed_by` | `fin_user(tenant_id, id)` |

CHECK：`out_transaction_id <> in_transaction_id`。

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

显式索引：`tenant_id, project_id, snapshot_id`。

唯一键：`tenant_id, project_id, generation`。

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

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id` | `fin_analysis(tenant_id, project_id, id)` |

CHECK：`period_start <= period_end`；`scope_kind IN ('GROSS','CONSOLIDATED')`。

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

显式索引：`tenant_id, project_id, analysis_id, scope_id, evidence_id`；`tenant_id, definition_version_id`。

唯一键：`tenant_id, project_id, analysis_id, scope_id, metric_code`；`tenant_id, project_id, analysis_id, id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id, scope_id, evidence_id` | `fin_evidence_set(tenant_id, project_id, analysis_id, scope_id, id)` |
| `tenant_id, definition_version_id` | `fin_config_version(tenant_id, id)` |

CHECK：`result_status IN ('OK','PARTIAL','NA')`；`result_status <> 'NA' OR (value_decimal IS NULL AND value_json IS NULL)`。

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

显式索引：`tenant_id, project_id, analysis_id, scope_id, evidence_id`；`tenant_id, project_id, dq_result_id`；`tenant_id, rule_version_id`。

唯一键：`tenant_id, project_id, analysis_id, scope_id, rule_version_id, subject_key`；`tenant_id, project_id, analysis_id, id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id, scope_id, evidence_id` | `fin_evidence_set(tenant_id, project_id, analysis_id, scope_id, id)` |
| `tenant_id, rule_version_id` | `fin_config_version(tenant_id, id)` |
| `tenant_id, project_id, dq_result_id` | `fin_dq_result(tenant_id, project_id, id)` |

CHECK：`outcome IN ('HIT','NOT_HIT','NOT_EVALUABLE','ERROR')`。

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

持久化任务：幂等、租约、fencing、输入固定。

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

主键：`tenant_id, project_id, id`。

唯一键：`tenant_id, project_id, task_type, idempotency_key`。

显式索引：`status, next_run_at, tenant_id, project_id, id`；`status, lease_until, tenant_id, project_id, id`；`tenant_id, project_id, analysis_id`；`tenant_id, project_id, draft_id`；`tenant_id, actor_id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id` | `fin_analysis(tenant_id, project_id, id)` |
| `tenant_id, project_id, draft_id` | `fin_draft(tenant_id, project_id, id)` |
| `tenant_id, actor_id` | `fin_user(tenant_id, id)` |

CHECK：`max_attempts > 0`；`attempt >= 0`；`status IN ('PENDING','RUNNING','WAITING_REVIEW','SUCCEEDED','FAILED','CANCELLED')`。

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

会话固定A；换版创建新分支。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `analysis_id` | `BIGINT NOT NULL` |
| `owner_id` | `BIGINT NOT NULL` |
| `parent_id` | `BIGINT NULL` |
| `title` | `VARCHAR(200) NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, parent_id`；`tenant_id, owner_id`。

唯一键：`tenant_id, project_id, analysis_id, id`。

| 本表逻辑关联字段 | 逻辑目标表及字段（非物理外键） |
|---|---|
| `tenant_id, project_id` | `fin_project(tenant_id, id)` |
| `tenant_id, project_id, analysis_id` | `fin_analysis(tenant_id, project_id, id)` |
| `tenant_id, project_id, parent_id` | `fin_conversation(tenant_id, project_id, id)` |
| `tenant_id, owner_id` | `fin_user(tenant_id, id)` |

### `fin_message`

授权会话消息与结构化引用，敏感内容加密。

| 字段 | SQL 类型与约束 |
|---|---|
| `tenant_id` | `BIGINT NOT NULL` |
| `project_id` | `BIGINT NOT NULL` |
| `id` | `BIGINT NOT NULL` |
| `conversation_id` | `BIGINT NOT NULL` |
| `seq` | `BIGINT NOT NULL` |
| `task_id` | `BIGINT NULL` |
| `message_role` | `VARCHAR(16) NOT NULL` |
| `content_cipher` | `LONGBLOB NOT NULL` |
| `key_ref` | `VARCHAR(128) NOT NULL` |
| `references_json` | `JSON NOT NULL` |
| `created_at` | `DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)` |

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, task_id`。

唯一键：`tenant_id, project_id, conversation_id, seq`。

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

只读分析投影元数据；不存凭证或真实明细。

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

主键：`tenant_id, project_id, id`。

显式索引：`tenant_id, project_id, analysis_id, scope_id, policy_sha256`。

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

显式索引：`tenant_id, template_version_id`；`tenant_id, author_id`；`tenant_id, submitted_by`。

唯一键：`tenant_id, project_id, analysis_id, report_id, version_no`。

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
| references_json / result_refs | 结构化指标/风险/证据标识，验证同A且授权 |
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

以下为V1.0粗估，不包含 ADR-09 新增候选索引的影响，需重新实测。以10万笔/项目、每S全量引用10万成员估算：若成员行含索引平均约150–300字节（粗估，不含页填充、其他表及日志），每S约15–30 MB，10个S约150–300 MB；实际取决于 InnoDB 页和索引，须用测试数据测量。原件不重复复制；证据仅复杂匹配物化，简单聚合使用可重放规范。若全量成员成本超标，后续评估差量引用或压缩，必须维持历史可复现。

数据保留期限、合法删除、备份RPO/RTO待评审。删除应遵循依赖顺序，经授权清理对象、缓存、索引、投影、报告及备份到期策略，保留最小合法审计；不得以历史不可变为由永久保存敏感数据。

## 7. DDL与种子目录

- [01-schema-candidate.sql](sql/01-schema-candidate.sql)：完整候选表结构。
- [02-dictionary-catalog-demo.sql](sql/02-dictionary-catalog-demo.sql)：仅模拟租户、40指标/14核验/16风险的编号占位，全部 DRAFT/禁用，未包含可执行公式或发布规则。
- [schema-model.json](schema-model.json)：机器可读模型，`fk` 均为空，`logical_references` 保留137项逻辑关系，`ix` 为候选显式索引。
- [03-logical-reference-audit.sql](sql/03-logical-reference-audit.sql)：137项只读孤立引用计数检查，仅测试库使用；生产按项目分批、授权及资源预算执行。

禁止在实际上游或生产库直接执行；第10–11阶段确认冲突、许可证、迁移工具与数据库版本后，拆分正式迁移并执行 Testcontainers/MySQL 集成测试。

## 参考基线

- PRD V1.0：F01–F12、AC01–AC12。
- Functional-Specification-V1.0-fixed：108项功能与版本交付边界。
- Interaction-Design-V1.0：工作区、版本联动与审批。
- Phase07：Transaction-Standard、Transaction-Classification、Data-Quality-Rules、Financial-Metrics、Risk-Rules、Due-Diligence-Report V1.0。
- System-Architecture-V1.1：ADR-01–09，第6、7、10、11、12节及 A01–A03 待决策项。

本文的类名、表名、索引、状态映射及物理实现为新设计，须评审后方可冻结；未进行真实系统或数据库验收。
