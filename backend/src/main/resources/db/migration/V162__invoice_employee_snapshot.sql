-- Employee snapshot for manually registered invoices.

ALTER TABLE `fin_invoice`
    ADD COLUMN `created_by` BIGINT NULL AFTER `company_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_invoice_employee` (`tenant_id`, `employee_id`);
