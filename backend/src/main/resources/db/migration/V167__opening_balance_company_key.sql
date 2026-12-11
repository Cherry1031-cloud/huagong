-- Opening balances are per company. The original unique key omitted company_id,
-- so a second company could not save the same account/year.

ALTER TABLE `fin_opening_balance`
    DROP INDEX `uk_opening_year_account`;

ALTER TABLE `fin_opening_balance`
    ADD UNIQUE KEY `uk_opening_year_company_account`
        (`tenant_id`, `fiscal_year`, `company_id`, `account_id`);
