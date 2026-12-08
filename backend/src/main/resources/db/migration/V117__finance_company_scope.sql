-- Company dimension for finance documents and the general ledger.

ALTER TABLE `fin_invoice`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_invoice_company` (`tenant_id`, `company_id`);

ALTER TABLE `fin_expense`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_expense_company` (`tenant_id`, `company_id`);

ALTER TABLE `fin_payable`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_payable_company` (`tenant_id`, `company_id`);

ALTER TABLE `fin_voucher`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_voucher_company` (`tenant_id`, `company_id`);

ALTER TABLE `fin_bank_account`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_bank_account_company` (`tenant_id`, `company_id`);

UPDATE `fin_invoice` d JOIN `sys_company` c
  ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id` WHERE d.`company_id` IS NULL;

UPDATE `fin_expense` d JOIN `sys_company` c
  ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id` WHERE d.`company_id` IS NULL;

UPDATE `fin_payable` d JOIN `sys_company` c
  ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id` WHERE d.`company_id` IS NULL;

UPDATE `fin_voucher` d JOIN `sys_company` c
  ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id` WHERE d.`company_id` IS NULL;

UPDATE `fin_bank_account` d JOIN `sys_company` c
  ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id` WHERE d.`company_id` IS NULL;
