-- Phase10.2 V2.0 候选全量 MySQL 8 DDL；仅空白金融设计库。
-- 不执行上游 DDL，不含跨库 FK、DROP、权限或生产数据；非升级迁移脚本。
-- ADR-09: logical references only. CHECK 需要 MySQL >=8.0.16。
SET NAMES utf8mb4;

-- 机构与隔离根
CREATE TABLE fin_tenant (
  id BIGINT NOT NULL,
  name VARCHAR(200) NOT NULL,
  status VARCHAR(24) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 机构内用户，认证身份由可信提供者解析
CREATE TABLE fin_user (
  tenant_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  subject_key VARCHAR(190) NOT NULL,
  display_name VARCHAR(120) NOT NULL,
  status VARCHAR(24) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `subject_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 机构角色及权限映射（权限码受控）
CREATE TABLE fin_role (
  tenant_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  role_code VARCHAR(64) NOT NULL,
  permissions JSON NOT NULL,
  revision BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`tenant_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 用户角色分配
CREATE TABLE fin_user_role (
  tenant_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (`tenant_id`, `user_id`, `role_id`),
  KEY ix_ref_01 (`tenant_id`, `role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 单企业尽调项目；当前主体名称仅供工作区显示
CREATE TABLE fin_project (
  tenant_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  project_code VARCHAR(64) NOT NULL,
  enterprise_name VARCHAR(200) NOT NULL,
  subject_ref VARCHAR(128) NULL,
  period_start DATE NOT NULL,
  period_end DATE NOT NULL,
  status VARCHAR(24) NOT NULL,
  authz_revision BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_code`),
  CHECK (period_start <= period_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 项目成员和范围授权；机构角色不自动获得流水访问
CREATE TABLE fin_project_member (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  scope_policy JSON NOT NULL,
  status VARCHAR(24) NOT NULL,
  revision BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`tenant_id`, `project_id`, `user_id`, `role_id`),
  KEY ix_ref_01 (`tenant_id`, `user_id`),
  KEY ix_ref_02 (`tenant_id`, `role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 已发布的模板、字典、计算器配置、风险与报告规则版本
CREATE TABLE fin_config_version (
  tenant_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  config_type VARCHAR(32) NOT NULL,
  config_code VARCHAR(64) NOT NULL,
  version_no INT NOT NULL,
  status VARCHAR(24) NOT NULL,
  body JSON NOT NULL,
  body_sha256 BINARY(32) NOT NULL,
  published_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `config_type`, `config_code`, `version_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 稳定账户标识，账户信息版本随快照固定
CREATE TABLE fin_account (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  account_match_hmac BINARY(32) NOT NULL,
  hmac_key_version INT NOT NULL,
  bank_code VARCHAR(64) NOT NULL,
  currency CHAR(3) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `bank_code`, `currency`, `hmac_key_version`, `account_match_hmac`),
  CHECK (currency = 'CNY')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 不可变账户资料版本：归属、加密账号、覆盖有效期
CREATE TABLE fin_account_version (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  holder_name VARCHAR(200) NOT NULL,
  account_cipher VARBINARY(1024) NOT NULL,
  key_ref VARCHAR(128) NOT NULL,
  active_from DATE NULL,
  active_to DATE NULL,
  verified TINYINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `account_id`, `version_no`),
  CHECK (active_from IS NULL OR active_to IS NULL OR active_from <= active_to)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 原件及替换关系，哈希唯一不泄漏跨项目存在性
CREATE TABLE fin_file (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  file_group_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  sha256 BINARY(32) NOT NULL,
  object_key VARCHAR(512) NOT NULL,
  object_version VARCHAR(128) NULL,
  original_name VARCHAR(255) NOT NULL,
  media_type VARCHAR(100) NOT NULL,
  size_bytes BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `sha256`),
  UNIQUE KEY uk_2 (`tenant_id`, `project_id`, `file_group_id`, `version_no`),
  CHECK (size_bytes > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 可修订草稿头；固定修订号控制并发
CREATE TABLE fin_draft (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  base_snapshot_id BIGINT NULL,
  revision BIGINT NOT NULL DEFAULT 0,
  subject_scope JSON NOT NULL,
  status VARCHAR(24) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `base_snapshot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 导入批次：每次明确模板版本与草稿，记录行数对账
CREATE TABLE fin_import_batch (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  file_id BIGINT NOT NULL,
  draft_id BIGINT NOT NULL,
  template_version_id BIGINT NOT NULL,
  request_hash BINARY(32) NOT NULL,
  status VARCHAR(24) NOT NULL,
  row_counts JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `request_hash`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `file_id`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `draft_id`),
  KEY ix_ref_03 (`tenant_id`, `template_version_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 不可变原始抽取记录，包括失败/排除位置
CREATE TABLE fin_raw_record (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  batch_id BIGINT NOT NULL,
  location_key VARCHAR(190) NOT NULL,
  source_location JSON NOT NULL,
  raw_payload_cipher LONGBLOB NOT NULL,
  key_ref VARCHAR(128) NOT NULL,
  row_status VARCHAR(24) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `batch_id`, `location_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 稳定交易ID，不以弱指纹自动合并
CREATE TABLE fin_transaction (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 不可变标准记录，含有效性与来源
CREATE TABLE fin_transaction_version (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  transaction_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  raw_record_id BIGINT NOT NULL,
  booking_date DATE NOT NULL,
  booking_time TIME(6) NULL,
  value_date DATE NULL,
  sequence_no VARCHAR(128) NULL,
  bank_transaction_no VARCHAR(128) NULL,
  direction VARCHAR(3) NOT NULL,
  currency CHAR(3) NOT NULL,
  amount DECIMAL(20,2) NOT NULL,
  balance_after DECIMAL(20,2) NULL,
  balance_kind VARCHAR(16) NULL,
  counterparty_name_cipher VARBINARY(1024) NULL,
  counterparty_account_hmac BINARY(32) NULL,
  description_cipher BLOB NULL,
  normalized_description_cipher BLOB NULL,
  key_ref VARCHAR(128) NULL,
  reversal_of_id BIGINT NULL,
  duplicate_of_id BIGINT NULL,
  validity_status VARCHAR(16) NOT NULL,
  correction_reason VARCHAR(500) NULL,
  corrected_by BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `transaction_id`, `version_no`),
  KEY ix_1 (`tenant_id`, `project_id`, `booking_date`, `transaction_id`, `version_no`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `raw_record_id`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `reversal_of_id`),
  KEY ix_ref_03 (`tenant_id`, `project_id`, `duplicate_of_id`),
  CHECK (direction IN ('IN','OUT')),
  CHECK (currency = 'CNY'),
  CHECK (amount > 0),
  CHECK (balance_after IS NULL OR balance_kind IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 同一标准版本的其他原始来源，重复确认证据
CREATE TABLE fin_transaction_source (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  transaction_id BIGINT NOT NULL,
  record_version INT NOT NULL,
  raw_record_id BIGINT NOT NULL,
  source_kind VARCHAR(24) NOT NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `transaction_id`, `record_version`, `raw_record_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `raw_record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 不可变分类版本；候选与已确认独立，绑定标准版本
CREATE TABLE fin_classification_version (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  transaction_id BIGINT NOT NULL,
  record_version INT NOT NULL,
  version_no INT NOT NULL,
  dictionary_version_id BIGINT NOT NULL,
  rule_version_id BIGINT NULL,
  cash_flow_type VARCHAR(32) NOT NULL,
  purpose_code VARCHAR(64) NOT NULL,
  counterparty_type VARCHAR(32) NOT NULL,
  relationship_tags JSON NOT NULL,
  analysis_tags JSON NOT NULL,
  classification_source VARCHAR(24) NOT NULL,
  review_status VARCHAR(16) NOT NULL,
  evidence JSON NOT NULL,
  reason VARCHAR(500) NULL,
  reviewed_by BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `transaction_id`, `record_version`, `version_no`),
  KEY ix_ref_01 (`tenant_id`, `dictionary_version_id`),
  KEY ix_ref_02 (`tenant_id`, `rule_version_id`),
  CHECK (cash_flow_type IN ('OPERATING','INVESTING','FINANCING','INTERNAL_TRANSFER','OTHER','UNKNOWN')),
  CHECK (review_status IN ('PENDING','CONFIRMED','REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 对手实体版本：身份归一化与关系确认依据
CREATE TABLE fin_entity_version (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  entity_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  display_name_cipher VARBINARY(1024) NOT NULL,
  identity_hmac BINARY(32) NULL,
  key_ref VARCHAR(128) NOT NULL,
  relationship_tags JSON NOT NULL,
  confirmation_status VARCHAR(24) NOT NULL,
  evidence JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `entity_id`, `version_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 固定草稿修订号、规则集及核验结果
CREATE TABLE fin_dq_run (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  draft_id BIGINT NOT NULL,
  draft_revision BIGINT NOT NULL,
  rule_manifest JSON NOT NULL,
  input_sha256 BINARY(32) NOT NULL,
  status VARCHAR(24) NOT NULL,
  summary JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  KEY ix_1 (`tenant_id`, `project_id`, `draft_id`, `draft_revision`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 每规则每对象的执行结果，含通过/不可核验/错误
CREATE TABLE fin_dq_result (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  run_id BIGINT NOT NULL,
  rule_version_id BIGINT NOT NULL,
  subject_key VARCHAR(128) NOT NULL,
  outcome VARCHAR(24) NOT NULL,
  severity VARCHAR(16) NOT NULL,
  actual_expected JSON NOT NULL,
  evidence JSON NOT NULL,
  limitations JSON NOT NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `run_id`, `rule_version_id`, `subject_key`),
  KEY ix_ref_01 (`tenant_id`, `rule_version_id`),
  CHECK (outcome IN ('PASS','HIT','NOT_EVALUABLE','ERROR'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 追加核验复核意见，旧意见不可覆盖
CREATE TABLE fin_dq_review (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  dq_result_id BIGINT NOT NULL,
  supersedes_id BIGINT NULL,
  status VARCHAR(16) NOT NULL,
  reviewer_id BIGINT NOT NULL,
  opinion VARCHAR(1000) NOT NULL,
  evidence JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  KEY ix_1 (`tenant_id`, `project_id`, `dq_result_id`, `id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `supersedes_id`),
  KEY ix_ref_02 (`tenant_id`, `reviewer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 不可变S头，固定DQ运行和资料范围
CREATE TABLE fin_snapshot (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  draft_id BIGINT NOT NULL,
  draft_revision BIGINT NOT NULL,
  dq_run_id BIGINT NOT NULL,
  dq_review_manifest JSON NOT NULL,
  subject_scope JSON NOT NULL,
  manifest_sha256 BINARY(32) NOT NULL,
  status VARCHAR(24) NOT NULL,
  published_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `draft_id`, `draft_revision`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `dq_run_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- draft 账户版本与可信覆盖区间清单
CREATE TABLE fin_draft_account (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  draft_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  account_version INT NOT NULL,
  coverage_intervals JSON NOT NULL,
  coverage_evidence JSON NOT NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `draft_id`, `account_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `account_id`, `account_version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- draft 文件及解析批次清单（含排除依据）
CREATE TABLE fin_draft_file (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  draft_id BIGINT NOT NULL,
  batch_id BIGINT NOT NULL,
  included TINYINT NOT NULL,
  reason VARCHAR(500) NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `draft_id`, `batch_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- draft 交易、标准版本、分类版本及对手版本引用
CREATE TABLE fin_draft_member (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  draft_id BIGINT NOT NULL,
  transaction_id BIGINT NOT NULL,
  record_version INT NOT NULL,
  classification_version INT NOT NULL,
  entity_id BIGINT NULL,
  entity_version INT NULL,
  included TINYINT NOT NULL,
  reason VARCHAR(500) NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `draft_id`, `transaction_id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `draft_id`, `transaction_id`, `record_version`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `transaction_id`, `record_version`, `classification_version`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `entity_id`, `entity_version`),
  CHECK ((entity_id IS NULL AND entity_version IS NULL) OR (entity_id IS NOT NULL AND entity_version IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- draft 已确认内部互转配对（两端完整引用）
CREATE TABLE fin_draft_transfer (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  draft_id BIGINT NOT NULL,
  out_transaction_id BIGINT NOT NULL,
  in_transaction_id BIGINT NOT NULL,
  out_record_version INT NOT NULL,
  in_record_version INT NOT NULL,
  confirmed_by BIGINT NOT NULL,
  evidence JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `draft_id`, `out_transaction_id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `draft_id`, `in_transaction_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `draft_id`, `out_transaction_id`, `out_record_version`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `draft_id`, `in_transaction_id`, `in_record_version`),
  KEY ix_ref_03 (`tenant_id`, `confirmed_by`),
  CHECK (out_transaction_id <> in_transaction_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- snapshot 账户版本与可信覆盖区间清单
CREATE TABLE fin_snapshot_account (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  snapshot_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  account_version INT NOT NULL,
  coverage_intervals JSON NOT NULL,
  coverage_evidence JSON NOT NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `snapshot_id`, `account_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `account_id`, `account_version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- snapshot 文件及解析批次清单（含排除依据）
CREATE TABLE fin_snapshot_file (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  snapshot_id BIGINT NOT NULL,
  batch_id BIGINT NOT NULL,
  included TINYINT NOT NULL,
  reason VARCHAR(500) NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `snapshot_id`, `batch_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- snapshot 交易、标准版本、分类版本及对手版本引用
CREATE TABLE fin_snapshot_member (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  snapshot_id BIGINT NOT NULL,
  transaction_id BIGINT NOT NULL,
  record_version INT NOT NULL,
  classification_version INT NOT NULL,
  entity_id BIGINT NULL,
  entity_version INT NULL,
  included TINYINT NOT NULL,
  reason VARCHAR(500) NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `snapshot_id`, `transaction_id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `snapshot_id`, `transaction_id`, `record_version`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `transaction_id`, `record_version`, `classification_version`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `entity_id`, `entity_version`),
  CHECK ((entity_id IS NULL AND entity_version IS NULL) OR (entity_id IS NOT NULL AND entity_version IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- snapshot 已确认内部互转配对（两端完整引用）
CREATE TABLE fin_snapshot_transfer (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  snapshot_id BIGINT NOT NULL,
  out_transaction_id BIGINT NOT NULL,
  in_transaction_id BIGINT NOT NULL,
  out_record_version INT NOT NULL,
  in_record_version INT NOT NULL,
  confirmed_by BIGINT NOT NULL,
  evidence JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `snapshot_id`, `out_transaction_id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `snapshot_id`, `in_transaction_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `snapshot_id`, `out_transaction_id`, `out_record_version`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `snapshot_id`, `in_transaction_id`, `in_record_version`),
  KEY ix_ref_03 (`tenant_id`, `confirmed_by`),
  CHECK (out_transaction_id <> in_transaction_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- A候选，固定S、代数、计算配置、预期结果清单；完成后不可改
CREATE TABLE fin_analysis (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  snapshot_id BIGINT NOT NULL,
  generation BIGINT NOT NULL,
  config_manifest JSON NOT NULL,
  expected_results JSON NOT NULL,
  input_sha256 BINARY(32) NOT NULL,
  status VARCHAR(24) NOT NULL,
  completed_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `generation`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `snapshot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 项目发布指针与分析目标；一项目一行
CREATE TABLE fin_project_head (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  latest_snapshot_id BIGINT NULL,
  current_analysis_id BIGINT NULL,
  target_generation BIGINT NOT NULL DEFAULT 0,
  revision BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`tenant_id`, `project_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `latest_snapshot_id`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `current_analysis_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 不可变分析范围：账户/期间/口径/维度/权限策略摘要
CREATE TABLE fin_analysis_scope (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  analysis_id BIGINT NOT NULL,
  scope_sha256 BINARY(32) NOT NULL,
  scope_kind VARCHAR(16) NOT NULL,
  period_start DATE NOT NULL,
  period_end DATE NOT NULL,
  scope_json JSON NOT NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `analysis_id`, `scope_sha256`),
  UNIQUE KEY uk_2 (`tenant_id`, `project_id`, `analysis_id`, `id`),
  CHECK (period_start <= period_end),
  CHECK (scope_kind IN ('GROSS','CONSOLIDATED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 证据清单或可复现查询规范，绑定A与范围
CREATE TABLE fin_evidence_set (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  analysis_id BIGINT NOT NULL,
  scope_id BIGINT NOT NULL,
  kind VARCHAR(24) NOT NULL,
  spec_json JSON NOT NULL,
  manifest_sha256 BINARY(32) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `analysis_id`, `scope_id`, `id`),
  UNIQUE KEY uk_2 (`tenant_id`, `project_id`, `analysis_id`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 显式参与/排除/配对证据，固定标准版本
CREATE TABLE fin_evidence_member (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  evidence_id BIGINT NOT NULL,
  transaction_id BIGINT NOT NULL,
  record_version INT NOT NULL,
  member_role VARCHAR(24) NOT NULL,
  reason VARCHAR(500) NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `evidence_id`, `transaction_id`, `record_version`, `member_role`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `transaction_id`, `record_version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 固定指标结果，数值或序列及局限；同A/范围/指标唯一
CREATE TABLE fin_metric_result (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  analysis_id BIGINT NOT NULL,
  scope_id BIGINT NOT NULL,
  metric_code CHAR(4) NOT NULL,
  definition_version_id BIGINT NOT NULL,
  calculator_version VARCHAR(64) NOT NULL,
  value_decimal DECIMAL(38,16) NULL,
  value_json JSON NULL,
  unit VARCHAR(16) NOT NULL,
  result_status VARCHAR(16) NOT NULL,
  limitations JSON NOT NULL,
  numerator DECIMAL(38,16) NULL,
  denominator DECIMAL(38,16) NULL,
  evidence_id BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `analysis_id`, `scope_id`, `metric_code`),
  UNIQUE KEY uk_2 (`tenant_id`, `project_id`, `analysis_id`, `id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `analysis_id`, `scope_id`, `evidence_id`),
  KEY ix_ref_02 (`tenant_id`, `definition_version_id`),
  CHECK (result_status IN ('OK','PARTIAL','NA')),
  CHECK (result_status <> 'NA' OR (value_decimal IS NULL AND value_json IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 每规则每范围对象一次执行，质量根因单独映射
CREATE TABLE fin_risk_result (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  analysis_id BIGINT NOT NULL,
  scope_id BIGINT NOT NULL,
  rule_version_id BIGINT NOT NULL,
  subject_key VARCHAR(128) NOT NULL,
  outcome VARCHAR(24) NOT NULL,
  actual_parameters JSON NOT NULL,
  limitations JSON NOT NULL,
  evidence_id BIGINT NOT NULL,
  dq_result_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `analysis_id`, `scope_id`, `rule_version_id`, `subject_key`),
  UNIQUE KEY uk_2 (`tenant_id`, `project_id`, `analysis_id`, `id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `analysis_id`, `scope_id`, `evidence_id`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `dq_result_id`),
  KEY ix_ref_03 (`tenant_id`, `rule_version_id`),
  CHECK (outcome IN ('HIT','NOT_HIT','NOT_EVALUABLE','ERROR'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 人工确认/排除风险线索，独立于A结果
CREATE TABLE fin_risk_review (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  risk_result_id BIGINT NOT NULL,
  reviewer_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL,
  opinion VARCHAR(1000) NOT NULL,
  evidence JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  KEY ix_1 (`tenant_id`, `project_id`, `risk_result_id`, `id`),
  KEY ix_ref_01 (`tenant_id`, `reviewer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 持久化业务任务与Graph运行绑定：幂等、租约、fencing、固定输入、恢复轮次
CREATE TABLE `fin_task` (
  `tenant_id` BIGINT NOT NULL,
  `project_id` BIGINT NOT NULL,
  `id` BIGINT NOT NULL,
  `task_type` VARCHAR(32) NOT NULL,
  `idempotency_key` BINARY(32) NOT NULL,
  `request_sha256` BINARY(32) NOT NULL,
  `input_manifest` JSON NOT NULL,
  `analysis_id` BIGINT NULL,
  `draft_id` BIGINT NULL,
  `actor_id` BIGINT NOT NULL,
  `authz_revision` BIGINT NOT NULL,
  `target_generation` BIGINT NULL,
  `status` VARCHAR(24) NOT NULL,
  `attempt` INT NOT NULL DEFAULT 0,
  `max_attempts` INT NOT NULL,
  `next_run_at` DATETIME(6) NOT NULL,
  `lease_until` DATETIME(6) NULL,
  `lease_owner` VARCHAR(128) NULL,
  `fencing_token` BIGINT NOT NULL DEFAULT 0,
  `cancel_requested` TINYINT NOT NULL DEFAULT 0,
  `checkpoint_ref` VARCHAR(255) NULL,
  `step_code` VARCHAR(64) NULL,
  `processed` BIGINT NOT NULL DEFAULT 0,
  `total` BIGINT NULL,
  `last_event_seq` BIGINT NOT NULL DEFAULT 0,
  `result_ref` VARCHAR(128) NULL,
  `error_code` VARCHAR(64) NULL,
  `error_summary` VARCHAR(500) NULL,
  `trace_id` VARCHAR(64) NOT NULL,
  `started_at` DATETIME(6) NULL,
  `finished_at` DATETIME(6) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `conversation_id` BIGINT NULL,
  `graph_namespace` VARBINARY(64) NULL,
  `graph_thread_ref` VARBINARY(190) NULL,
  `feedback_epoch` BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `task_type`, `idempotency_key`),
  UNIQUE KEY uk_2 (`graph_namespace`, `graph_thread_ref`),
  KEY ix_01 (`status`, `next_run_at`, `tenant_id`, `project_id`, `id`),
  KEY ix_02 (`status`, `lease_until`, `tenant_id`, `project_id`, `id`),
  KEY ix_03 (`tenant_id`, `project_id`, `analysis_id`),
  KEY ix_04 (`tenant_id`, `project_id`, `draft_id`),
  KEY ix_05 (`tenant_id`, `actor_id`),
  KEY ix_06 (`tenant_id`, `project_id`, `conversation_id`, `status`),
  CHECK (max_attempts > 0),
  CHECK (attempt >= 0),
  CHECK (status IN ('PENDING','RUNNING','WAITING_REVIEW','SUCCEEDED','FAILED','CANCELLED')),
  CHECK ((graph_namespace IS NULL AND graph_thread_ref IS NULL) OR (graph_namespace IS NOT NULL AND graph_thread_ref IS NOT NULL AND conversation_id IS NOT NULL)),
  CHECK (feedback_epoch >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 步骤级幂等产物与执行记录
CREATE TABLE fin_task_step (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  step_key VARCHAR(128) NOT NULL,
  input_sha256 BINARY(32) NOT NULL,
  fencing_token BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  output_ref VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `task_id`, `step_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 可重放SSE事件，递增序号
CREATE TABLE fin_task_event (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  seq BIGINT NOT NULL,
  event_type VARCHAR(40) NOT NULL,
  payload JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `task_id`, `seq`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 金融会话绑定：固定A、权限、上游会话引用；不保存上游标题或正文
CREATE TABLE `fin_conversation` (
  `tenant_id` BIGINT NOT NULL,
  `project_id` BIGINT NOT NULL,
  `id` BIGINT NOT NULL,
  `analysis_id` BIGINT NOT NULL,
  `owner_id` BIGINT NOT NULL,
  `parent_id` BIGINT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `upstream_namespace` VARBINARY(64) NOT NULL,
  `upstream_session_ref` VARBINARY(190) NULL,
  `upstream_agent_ref` VARBINARY(190) NOT NULL,
  `binding_status` VARCHAR(24) NOT NULL,
  `authz_revision` BIGINT NOT NULL,
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `analysis_id`, `id`),
  UNIQUE KEY uk_2 (`upstream_namespace`, `upstream_session_ref`),
  KEY ix_01 (`tenant_id`, `project_id`, `parent_id`),
  KEY ix_02 (`tenant_id`, `owner_id`),
  CHECK (binding_status IN ('PENDING','BOUND','FAILED','REVOKED')),
  CHECK (binding_status <> 'BOUND' OR upstream_session_ref IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 金融消息证据索引：上游消息引用、摘要哈希、固定A的结构化结果引用；不重复保存消息正文
CREATE TABLE `fin_message` (
  `tenant_id` BIGINT NOT NULL,
  `project_id` BIGINT NOT NULL,
  `id` BIGINT NOT NULL,
  `conversation_id` BIGINT NOT NULL,
  `seq` BIGINT NOT NULL,
  `task_id` BIGINT NULL,
  `references_json` JSON NOT NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `upstream_message_ref` VARBINARY(190) NOT NULL,
  `content_sha256` BINARY(32) NOT NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `conversation_id`, `seq`),
  UNIQUE KEY uk_2 (`tenant_id`, `project_id`, `conversation_id`, `upstream_message_ref`),
  KEY ix_01 (`tenant_id`, `project_id`, `task_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 工具调用审计，记录脱敏参数和结果引用
CREATE TABLE fin_tool_execution (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  call_key VARCHAR(128) NOT NULL,
  tool_code VARCHAR(64) NOT NULL,
  input_digest BINARY(32) NOT NULL,
  result_refs JSON NOT NULL,
  status VARCHAR(24) NOT NULL,
  elapsed_ms BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `task_id`, `call_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 固定A/授权范围的只读投影及上游数据源绑定，不存秘密凭证或真实明细
CREATE TABLE `fin_query_projection` (
  `tenant_id` BIGINT NOT NULL,
  `project_id` BIGINT NOT NULL,
  `id` BIGINT NOT NULL,
  `analysis_id` BIGINT NOT NULL,
  `scope_id` BIGINT NOT NULL,
  `policy_sha256` BINARY(32) NOT NULL,
  `authz_revision` BIGINT NOT NULL,
  `dataset_ref` VARCHAR(255) NOT NULL,
  `credential_ref` VARCHAR(255) NOT NULL,
  `status` VARCHAR(24) NOT NULL,
  `expires_at` DATETIME(6) NULL,
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `upstream_namespace` VARBINARY(64) NULL,
  `upstream_datasource_ref` VARBINARY(190) NULL,
  `source_identity_sha256` BINARY(32) NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  UNIQUE KEY uk_1 (`upstream_namespace`, `upstream_datasource_ref`),
  KEY ix_01 (`tenant_id`, `project_id`, `analysis_id`, `scope_id`, `policy_sha256`),
  CHECK ((upstream_namespace IS NULL AND upstream_datasource_ref IS NULL AND source_identity_sha256 IS NULL) OR (upstream_namespace IS NOT NULL AND upstream_datasource_ref IS NOT NULL AND source_identity_sha256 IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 稳定报告标识
CREATE TABLE fin_report (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 不可变报告内容修订；审批状态单独流转
CREATE TABLE fin_report_version (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  report_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  analysis_id BIGINT NOT NULL,
  template_version_id BIGINT NOT NULL,
  author_id BIGINT NOT NULL,
  submitted_by BIGINT NULL,
  status VARCHAR(24) NOT NULL,
  revision BIGINT NOT NULL DEFAULT 0,
  content_cipher LONGBLOB NOT NULL,
  key_ref VARCHAR(128) NOT NULL,
  content_sha256 BINARY(32) NOT NULL,
  generation_manifest JSON NOT NULL,
  review_snapshot JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `report_id`, `version_no`),
  UNIQUE KEY uk_1 (`tenant_id`, `project_id`, `analysis_id`, `report_id`, `version_no`),
  KEY ix_ref_01 (`tenant_id`, `template_version_id`),
  KEY ix_ref_02 (`tenant_id`, `author_id`),
  KEY ix_ref_03 (`tenant_id`, `submitted_by`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 报告章节引用同A指标，禁止跨分析版本拼接
CREATE TABLE fin_report_metric_ref (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  analysis_id BIGINT NOT NULL,
  report_id BIGINT NOT NULL,
  report_version INT NOT NULL,
  section_code VARCHAR(64) NOT NULL,
  metric_result_id BIGINT NOT NULL,
  PRIMARY KEY (`tenant_id`, `project_id`, `report_id`, `report_version`, `section_code`, `metric_result_id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `analysis_id`, `report_id`, `report_version`),
  KEY ix_ref_02 (`tenant_id`, `project_id`, `analysis_id`, `metric_result_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 提交、退回、审批、发布的追加记录
CREATE TABLE fin_report_action (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  report_id BIGINT NOT NULL,
  report_version INT NOT NULL,
  actor_id BIGINT NOT NULL,
  action_code VARCHAR(24) NOT NULL,
  from_status VARCHAR(24) NOT NULL,
  to_status VARCHAR(24) NOT NULL,
  opinion VARCHAR(1000) NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  KEY ix_1 (`tenant_id`, `project_id`, `report_id`, `report_version`, `id`),
  KEY ix_ref_01 (`tenant_id`, `actor_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 授权导出产物元信息，不作为公开链接
CREATE TABLE fin_report_artifact (
  tenant_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  report_id BIGINT NOT NULL,
  report_version INT NOT NULL,
  exported_by BIGINT NOT NULL,
  format_code VARCHAR(16) NOT NULL,
  object_key VARCHAR(512) NOT NULL,
  sha256 BINARY(32) NOT NULL,
  policy_sha256 BINARY(32) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `project_id`, `id`),
  KEY ix_ref_01 (`tenant_id`, `project_id`, `report_id`, `report_version`),
  KEY ix_ref_02 (`tenant_id`, `exported_by`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 追加审计：权限、修订、外发、导出等；支持机构级事件
CREATE TABLE fin_audit_event (
  tenant_id BIGINT NOT NULL,
  id BIGINT NOT NULL,
  project_id BIGINT NULL,
  actor_id BIGINT NULL,
  action_code VARCHAR(64) NOT NULL,
  object_ref VARCHAR(128) NULL,
  trace_id VARCHAR(64) NOT NULL,
  details_redacted JSON NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`tenant_id`, `id`),
  KEY ix_1 (`tenant_id`, `project_id`, `created_at`, `id`),
  KEY ix_ref_01 (`tenant_id`, `actor_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
