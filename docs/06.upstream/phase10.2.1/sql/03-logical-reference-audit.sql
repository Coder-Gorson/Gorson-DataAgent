-- V2.0 只读逻辑引用核查；仅测试库；生产必须按授权范围分批。
-- 任何可空键为NULL则跳过；不能代替事务、授权、JSON校验或上游引用对账。

SELECT 'fin_user:01 -> fin_tenant' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_user` c
WHERE c.`tenant_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_tenant` p WHERE p.`id` = c.`tenant_id`);

SELECT 'fin_role:01 -> fin_tenant' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_role` c
WHERE c.`tenant_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_tenant` p WHERE p.`id` = c.`tenant_id`);

SELECT 'fin_user_role:01 -> fin_tenant' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_user_role` c
WHERE c.`tenant_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_tenant` p WHERE p.`id` = c.`tenant_id`);

SELECT 'fin_user_role:02 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_user_role` c
WHERE c.`tenant_id` IS NOT NULL AND c.`user_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`user_id`);

SELECT 'fin_user_role:03 -> fin_role' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_user_role` c
WHERE c.`tenant_id` IS NOT NULL AND c.`role_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_role` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`role_id`);

SELECT 'fin_project:01 -> fin_tenant' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_project` c
WHERE c.`tenant_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_tenant` p WHERE p.`id` = c.`tenant_id`);

SELECT 'fin_project_member:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_project_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_project_member:02 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_project_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`user_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`user_id`);

SELECT 'fin_project_member:03 -> fin_role' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_project_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`role_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_role` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`role_id`);

SELECT 'fin_config_version:01 -> fin_tenant' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_config_version` c
WHERE c.`tenant_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_tenant` p WHERE p.`id` = c.`tenant_id`);

SELECT 'fin_account:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_account` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_account_version:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_account_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_account_version:02 -> fin_account' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_account_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`account_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_account` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`account_id`);

SELECT 'fin_file:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_file` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_draft:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_draft:02 -> fin_snapshot' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`base_snapshot_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`base_snapshot_id`);

SELECT 'fin_import_batch:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_import_batch` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_import_batch:02 -> fin_file' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_import_batch` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`file_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_file` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`file_id`);

SELECT 'fin_import_batch:03 -> fin_draft' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_import_batch` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`draft_id`);

SELECT 'fin_import_batch:04 -> fin_config_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_import_batch` c
WHERE c.`tenant_id` IS NOT NULL AND c.`template_version_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_config_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`template_version_id`);

SELECT 'fin_raw_record:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_raw_record` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_raw_record:02 -> fin_import_batch' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_raw_record` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`batch_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_import_batch` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`batch_id`);

SELECT 'fin_transaction:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_transaction:02 -> fin_account' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`account_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_account` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`account_id`);

SELECT 'fin_transaction_version:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_transaction_version:02 -> fin_transaction' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`transaction_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_transaction` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`transaction_id`);

SELECT 'fin_transaction_version:03 -> fin_raw_record' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`raw_record_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_raw_record` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`raw_record_id`);

SELECT 'fin_transaction_version:04 -> fin_transaction' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`reversal_of_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_transaction` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`reversal_of_id`);

SELECT 'fin_transaction_version:05 -> fin_transaction' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`duplicate_of_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_transaction` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`duplicate_of_id`);

SELECT 'fin_transaction_source:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_source` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_transaction_source:02 -> fin_transaction_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_source` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`transaction_id` IS NOT NULL AND c.`record_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_transaction_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`transaction_id` = c.`transaction_id` AND p.`version_no` = c.`record_version`);

SELECT 'fin_transaction_source:03 -> fin_raw_record' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_transaction_source` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`raw_record_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_raw_record` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`raw_record_id`);

SELECT 'fin_classification_version:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_classification_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_classification_version:02 -> fin_transaction_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_classification_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`transaction_id` IS NOT NULL AND c.`record_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_transaction_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`transaction_id` = c.`transaction_id` AND p.`version_no` = c.`record_version`);

SELECT 'fin_classification_version:03 -> fin_config_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_classification_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`dictionary_version_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_config_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`dictionary_version_id`);

SELECT 'fin_classification_version:04 -> fin_config_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_classification_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`rule_version_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_config_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`rule_version_id`);

SELECT 'fin_entity_version:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_entity_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_dq_run:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_run` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_dq_run:02 -> fin_draft' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_run` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`draft_id`);

SELECT 'fin_dq_result:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_dq_result:02 -> fin_dq_run' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`run_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_dq_run` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`run_id`);

SELECT 'fin_dq_result:03 -> fin_config_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`rule_version_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_config_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`rule_version_id`);

SELECT 'fin_dq_review:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_review` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_dq_review:02 -> fin_dq_result' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_review` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`dq_result_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_dq_result` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`dq_result_id`);

SELECT 'fin_dq_review:03 -> fin_dq_review' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_review` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`supersedes_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_dq_review` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`supersedes_id`);

SELECT 'fin_dq_review:04 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_dq_review` c
WHERE c.`tenant_id` IS NOT NULL AND c.`reviewer_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`reviewer_id`);

SELECT 'fin_snapshot:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_snapshot:02 -> fin_draft' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`draft_id`);

SELECT 'fin_snapshot:03 -> fin_dq_run' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`dq_run_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_dq_run` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`dq_run_id`);

SELECT 'fin_draft_account:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_account` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_draft_account:02 -> fin_draft' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_account` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`draft_id`);

SELECT 'fin_draft_account:03 -> fin_account_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_account` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`account_id` IS NOT NULL AND c.`account_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_account_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`account_id` = c.`account_id` AND p.`version_no` = c.`account_version`);

SELECT 'fin_draft_file:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_file` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_draft_file:02 -> fin_draft' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_file` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`draft_id`);

SELECT 'fin_draft_file:03 -> fin_import_batch' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_file` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`batch_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_import_batch` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`batch_id`);

SELECT 'fin_draft_member:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_draft_member:02 -> fin_draft' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`draft_id`);

SELECT 'fin_draft_member:03 -> fin_classification_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`transaction_id` IS NOT NULL AND c.`record_version` IS NOT NULL AND c.`classification_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_classification_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`transaction_id` = c.`transaction_id` AND p.`record_version` = c.`record_version` AND p.`version_no` = c.`classification_version`);

SELECT 'fin_draft_member:04 -> fin_entity_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`entity_id` IS NOT NULL AND c.`entity_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_entity_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`entity_id` = c.`entity_id` AND p.`version_no` = c.`entity_version`);

SELECT 'fin_draft_transfer:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_draft_transfer:02 -> fin_draft_member' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL AND c.`out_transaction_id` IS NOT NULL AND c.`out_record_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft_member` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`draft_id` = c.`draft_id` AND p.`transaction_id` = c.`out_transaction_id` AND p.`record_version` = c.`out_record_version`);

SELECT 'fin_draft_transfer:03 -> fin_draft_member' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL AND c.`in_transaction_id` IS NOT NULL AND c.`in_record_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft_member` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`draft_id` = c.`draft_id` AND p.`transaction_id` = c.`in_transaction_id` AND p.`record_version` = c.`in_record_version`);

SELECT 'fin_draft_transfer:04 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_draft_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`confirmed_by` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`confirmed_by`);

SELECT 'fin_snapshot_account:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_account` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_snapshot_account:02 -> fin_snapshot' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_account` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`snapshot_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`snapshot_id`);

SELECT 'fin_snapshot_account:03 -> fin_account_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_account` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`account_id` IS NOT NULL AND c.`account_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_account_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`account_id` = c.`account_id` AND p.`version_no` = c.`account_version`);

SELECT 'fin_snapshot_file:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_file` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_snapshot_file:02 -> fin_snapshot' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_file` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`snapshot_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`snapshot_id`);

SELECT 'fin_snapshot_file:03 -> fin_import_batch' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_file` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`batch_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_import_batch` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`batch_id`);

SELECT 'fin_snapshot_member:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_snapshot_member:02 -> fin_snapshot' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`snapshot_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`snapshot_id`);

SELECT 'fin_snapshot_member:03 -> fin_classification_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`transaction_id` IS NOT NULL AND c.`record_version` IS NOT NULL AND c.`classification_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_classification_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`transaction_id` = c.`transaction_id` AND p.`record_version` = c.`record_version` AND p.`version_no` = c.`classification_version`);

SELECT 'fin_snapshot_member:04 -> fin_entity_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`entity_id` IS NOT NULL AND c.`entity_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_entity_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`entity_id` = c.`entity_id` AND p.`version_no` = c.`entity_version`);

SELECT 'fin_snapshot_transfer:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_snapshot_transfer:02 -> fin_snapshot_member' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`snapshot_id` IS NOT NULL AND c.`out_transaction_id` IS NOT NULL AND c.`out_record_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot_member` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`snapshot_id` = c.`snapshot_id` AND p.`transaction_id` = c.`out_transaction_id` AND p.`record_version` = c.`out_record_version`);

SELECT 'fin_snapshot_transfer:03 -> fin_snapshot_member' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`snapshot_id` IS NOT NULL AND c.`in_transaction_id` IS NOT NULL AND c.`in_record_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot_member` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`snapshot_id` = c.`snapshot_id` AND p.`transaction_id` = c.`in_transaction_id` AND p.`record_version` = c.`in_record_version`);

SELECT 'fin_snapshot_transfer:04 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_snapshot_transfer` c
WHERE c.`tenant_id` IS NOT NULL AND c.`confirmed_by` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`confirmed_by`);

SELECT 'fin_analysis:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_analysis` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_analysis:02 -> fin_snapshot' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_analysis` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`snapshot_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`snapshot_id`);

SELECT 'fin_project_head:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_project_head` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_project_head:02 -> fin_snapshot' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_project_head` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`latest_snapshot_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_snapshot` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`latest_snapshot_id`);

SELECT 'fin_project_head:03 -> fin_analysis' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_project_head` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`current_analysis_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_analysis` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`current_analysis_id`);

SELECT 'fin_analysis_scope:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_analysis_scope` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_analysis_scope:02 -> fin_analysis' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_analysis_scope` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_analysis` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`analysis_id`);

SELECT 'fin_evidence_set:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_evidence_set` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_evidence_set:02 -> fin_analysis_scope' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_evidence_set` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL AND c.`scope_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_analysis_scope` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`analysis_id` = c.`analysis_id` AND p.`id` = c.`scope_id`);

SELECT 'fin_evidence_member:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_evidence_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_evidence_member:02 -> fin_evidence_set' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_evidence_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`evidence_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_evidence_set` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`evidence_id`);

SELECT 'fin_evidence_member:03 -> fin_transaction_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_evidence_member` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`transaction_id` IS NOT NULL AND c.`record_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_transaction_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`transaction_id` = c.`transaction_id` AND p.`version_no` = c.`record_version`);

SELECT 'fin_metric_result:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_metric_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_metric_result:02 -> fin_evidence_set' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_metric_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL AND c.`scope_id` IS NOT NULL AND c.`evidence_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_evidence_set` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`analysis_id` = c.`analysis_id` AND p.`scope_id` = c.`scope_id` AND p.`id` = c.`evidence_id`);

SELECT 'fin_metric_result:03 -> fin_config_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_metric_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`definition_version_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_config_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`definition_version_id`);

SELECT 'fin_risk_result:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_risk_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_risk_result:02 -> fin_evidence_set' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_risk_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL AND c.`scope_id` IS NOT NULL AND c.`evidence_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_evidence_set` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`analysis_id` = c.`analysis_id` AND p.`scope_id` = c.`scope_id` AND p.`id` = c.`evidence_id`);

SELECT 'fin_risk_result:03 -> fin_config_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_risk_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`rule_version_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_config_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`rule_version_id`);

SELECT 'fin_risk_result:04 -> fin_dq_result' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_risk_result` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`dq_result_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_dq_result` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`dq_result_id`);

SELECT 'fin_risk_review:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_risk_review` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_risk_review:02 -> fin_risk_result' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_risk_review` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`risk_result_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_risk_result` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`risk_result_id`);

SELECT 'fin_risk_review:03 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_risk_review` c
WHERE c.`tenant_id` IS NOT NULL AND c.`reviewer_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`reviewer_id`);

SELECT 'fin_task:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_task:02 -> fin_analysis' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_analysis` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`analysis_id`);

SELECT 'fin_task:03 -> fin_draft' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`draft_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_draft` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`draft_id`);

SELECT 'fin_task:04 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task` c
WHERE c.`tenant_id` IS NOT NULL AND c.`actor_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`actor_id`);

SELECT 'fin_task:05 -> fin_conversation' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`conversation_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_conversation` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`conversation_id`);

SELECT 'fin_task_step:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task_step` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_task_step:02 -> fin_task' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task_step` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`task_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_task` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`task_id`);

SELECT 'fin_task_event:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task_event` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_task_event:02 -> fin_task' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_task_event` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`task_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_task` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`task_id`);

SELECT 'fin_conversation:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_conversation` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_conversation:02 -> fin_analysis' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_conversation` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_analysis` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`analysis_id`);

SELECT 'fin_conversation:03 -> fin_conversation' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_conversation` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`parent_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_conversation` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`parent_id`);

SELECT 'fin_conversation:04 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_conversation` c
WHERE c.`tenant_id` IS NOT NULL AND c.`owner_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`owner_id`);

SELECT 'fin_message:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_message` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_message:02 -> fin_conversation' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_message` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`conversation_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_conversation` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`conversation_id`);

SELECT 'fin_message:03 -> fin_task' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_message` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`task_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_task` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`task_id`);

SELECT 'fin_tool_execution:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_tool_execution` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_tool_execution:02 -> fin_task' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_tool_execution` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`task_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_task` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`task_id`);

SELECT 'fin_query_projection:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_query_projection` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_query_projection:02 -> fin_analysis_scope' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_query_projection` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL AND c.`scope_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_analysis_scope` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`analysis_id` = c.`analysis_id` AND p.`id` = c.`scope_id`);

SELECT 'fin_report:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_report_version:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_report_version:02 -> fin_report' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`report_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_report` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`report_id`);

SELECT 'fin_report_version:03 -> fin_analysis' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_analysis` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`id` = c.`analysis_id`);

SELECT 'fin_report_version:04 -> fin_config_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`template_version_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_config_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`template_version_id`);

SELECT 'fin_report_version:05 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`author_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`author_id`);

SELECT 'fin_report_version:06 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_version` c
WHERE c.`tenant_id` IS NOT NULL AND c.`submitted_by` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`submitted_by`);

SELECT 'fin_report_metric_ref:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_metric_ref` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_report_metric_ref:02 -> fin_report_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_metric_ref` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL AND c.`report_id` IS NOT NULL AND c.`report_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_report_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`analysis_id` = c.`analysis_id` AND p.`report_id` = c.`report_id` AND p.`version_no` = c.`report_version`);

SELECT 'fin_report_metric_ref:03 -> fin_metric_result' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_metric_ref` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`analysis_id` IS NOT NULL AND c.`metric_result_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_metric_result` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`analysis_id` = c.`analysis_id` AND p.`id` = c.`metric_result_id`);

SELECT 'fin_report_action:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_action` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_report_action:02 -> fin_report_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_action` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`report_id` IS NOT NULL AND c.`report_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_report_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`report_id` = c.`report_id` AND p.`version_no` = c.`report_version`);

SELECT 'fin_report_action:03 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_action` c
WHERE c.`tenant_id` IS NOT NULL AND c.`actor_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`actor_id`);

SELECT 'fin_report_artifact:01 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_artifact` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_report_artifact:02 -> fin_report_version' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_artifact` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL AND c.`report_id` IS NOT NULL AND c.`report_version` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_report_version` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`project_id` = c.`project_id` AND p.`report_id` = c.`report_id` AND p.`version_no` = c.`report_version`);

SELECT 'fin_report_artifact:03 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_report_artifact` c
WHERE c.`tenant_id` IS NOT NULL AND c.`exported_by` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`exported_by`);

SELECT 'fin_audit_event:01 -> fin_tenant' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_audit_event` c
WHERE c.`tenant_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_tenant` p WHERE p.`id` = c.`tenant_id`);

SELECT 'fin_audit_event:02 -> fin_project' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_audit_event` c
WHERE c.`tenant_id` IS NOT NULL AND c.`project_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_project` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`project_id`);

SELECT 'fin_audit_event:03 -> fin_user' AS relation_name, COUNT(*) AS orphan_count
FROM `fin_audit_event` c
WHERE c.`tenant_id` IS NOT NULL AND c.`actor_id` IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `fin_user` p WHERE p.`tenant_id` = c.`tenant_id` AND p.`id` = c.`actor_id`);
