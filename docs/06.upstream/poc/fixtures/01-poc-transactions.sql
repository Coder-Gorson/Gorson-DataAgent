-- Synthetic POC fixture ONLY. Create the dedicated dataagent_poc_demo schema separately after authorization.
-- Qualified names prevent accidental writes to the currently selected management database.
-- This is intentionally non-idempotent: if the table exists, inspect and stop; do not use --force.
CREATE TABLE dataagent_poc_demo.poc_transaction (
  transaction_id VARCHAR(16) NOT NULL,
  transaction_date DATE NOT NULL,
  account_id VARCHAR(32) NOT NULL,
  direction VARCHAR(3) NOT NULL,
  cash_flow_type VARCHAR(16) NOT NULL,
  amount DECIMAL(20,2) NOT NULL,
  description VARCHAR(100) NOT NULL,
  PRIMARY KEY (transaction_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO dataagent_poc_demo.poc_transaction (transaction_id,transaction_date,account_id,direction,cash_flow_type,amount,description) VALUES
  ('T001','2026-01-03','POC_ACCOUNT_01','IN','OPERATING',800000.00,'销售货款'),
  ('T002','2026-01-07','POC_ACCOUNT_01','IN','OPERATING',200000.00,'销售货款'),
  ('T003','2026-01-10','POC_ACCOUNT_01','IN','FINANCING',500000.00,'银行借款'),
  ('T004','2026-01-15','POC_ACCOUNT_01','OUT','OPERATING',300000.00,'采购货款'),
  ('T005','2026-01-25','POC_ACCOUNT_01','OUT','OPERATING',100000.00,'工资支出');

-- Independent SQL baseline (read-only).
SELECT SUM(CASE WHEN direction = 'IN' THEN amount ELSE 0 END) AS total_inflow,
       SUM(CASE WHEN direction = 'OUT' THEN amount ELSE 0 END) AS total_outflow,
       COUNT(*) AS row_count
FROM dataagent_poc_demo.poc_transaction;
