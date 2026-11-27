-- Report aggregation indexes.

ALTER TABLE `fin_voucher`
    ADD KEY `idx_voucher_tenant_status_date` (`tenant_id`, `status`, `voucher_date`);

ALTER TABLE `fin_voucher_entry`
    ADD KEY `idx_entry_tenant_voucher` (`tenant_id`, `voucher_id`),
    ADD KEY `idx_entry_tenant_account` (`tenant_id`, `account_id`);
