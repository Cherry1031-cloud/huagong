-- Seeds a large, isolated ledger dataset for load tests.
-- Usage:
--   1. Create tenant `perf` through the platform API (admin / Admin@123).
--   2. mysql -h 127.0.0.1 -P 3307 -uroot -p huagong_erp < ops/seed-finance-large.sql
--   3. k6 run -e TENANT=perf -e VUS=10 -e HOLD=5m ops/k6-soak.js
--
-- The data is tagged source_type='LOAD_TEST' and only touches the perf tenant,
-- so it never affects the default tenant or test fixtures.

SET SESSION cte_max_recursion_depth = 1000000;
SET @rows = 100000;

SET @tid = (SELECT id FROM sys_tenant WHERE code = 'perf' LIMIT 1);
SET @debit_account = (SELECT id FROM fin_account WHERE tenant_id = @tid AND code = '1001' LIMIT 1);
SET @credit_account = (SELECT id FROM fin_account WHERE tenant_id = @tid AND code = '1002' LIMIT 1);
SELECT @tid AS tenant_id, @debit_account AS debit_account, @credit_account AS credit_account;

INSERT IGNORE INTO `fin_voucher`
(`id`, `tenant_id`, `code`, `voucher_date`, `period`, `status`, `source_type`,
 `total_debit`, `total_credit`, `remark`, `posted_at`)
WITH RECURSIVE seq(n) AS (
    SELECT 1
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < @rows
)
SELECT 900000000000000000 + n,
       @tid,
       CONCAT('LOAD', LPAD(n, 8, '0')),
       DATE_SUB(CURDATE(), INTERVAL (n % 1095) DAY),
       DATE_FORMAT(DATE_SUB(CURDATE(), INTERVAL (n % 1095) DAY), '%Y-%m'),
       'POSTED',
       'LOAD_TEST',
       100 + (n % 1000),
       100 + (n % 1000),
       '压测数据',
       NOW()
FROM seq;

INSERT IGNORE INTO `fin_voucher_entry`
(`id`, `tenant_id`, `voucher_id`, `line_no`, `account_id`, `account_code`,
 `account_name`, `summary`, `debit`, `credit`)
WITH RECURSIVE seq(n) AS (
    SELECT 1
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < @rows
)
SELECT 910000000000000000 + n * 2,
       @tid,
       900000000000000000 + n,
       1,
       @debit_account,
       '1001',
       '库存现金',
       '压测借方',
       100 + (n % 1000),
       0
FROM seq
UNION ALL
SELECT 910000000000000001 + n * 2,
       @tid,
       900000000000000000 + n,
       2,
       @credit_account,
       '1002',
       '银行存款',
       '压测贷方',
       0,
       100 + (n % 1000)
FROM seq;

SELECT COUNT(*) AS vouchers FROM fin_voucher WHERE tenant_id = @tid AND source_type = 'LOAD_TEST';
SELECT COUNT(*) AS entries
FROM fin_voucher_entry e
JOIN fin_voucher v ON v.id = e.voucher_id
WHERE v.tenant_id = @tid AND v.source_type = 'LOAD_TEST';
