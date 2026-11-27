-- Removes the load-test ledger data seeded by ops/seed-finance-large.sql.

SET @tid = (SELECT id FROM sys_tenant WHERE code = 'perf' LIMIT 1);

DELETE e FROM fin_voucher_entry e
JOIN fin_voucher v ON v.id = e.voucher_id
WHERE v.tenant_id = @tid AND v.source_type = 'LOAD_TEST';

DELETE FROM fin_voucher
WHERE tenant_id = @tid AND source_type = 'LOAD_TEST';

SELECT COUNT(*) AS remaining_vouchers
FROM fin_voucher
WHERE tenant_id = @tid AND source_type = 'LOAD_TEST';
