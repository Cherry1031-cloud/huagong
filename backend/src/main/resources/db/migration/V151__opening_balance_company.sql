-- Opening balances are scoped per company.

ALTER TABLE `fin_opening_balance`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_opening_company` (`tenant_id`, `fiscal_year`, `company_id`);
