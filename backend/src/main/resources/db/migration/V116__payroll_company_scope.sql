-- Company dimension for payroll snapshots. Employee company wins; otherwise the
-- tenant default company is used for legacy rows.

ALTER TABLE `hr_payroll`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_payroll_company` (`tenant_id`, `company_id`, `period`);

UPDATE `hr_payroll` p
JOIN `hr_employee` e ON e.`tenant_id` = p.`tenant_id` AND e.`user_id` = p.`user_id`
SET p.`company_id` = e.`company_id`
WHERE p.`company_id` IS NULL AND e.`deleted_at` IS NULL;

UPDATE `hr_payroll` p
JOIN `sys_company` c ON c.`tenant_id` = p.`tenant_id` AND c.`is_default` = 1
SET p.`company_id` = c.`id`
WHERE p.`company_id` IS NULL;
