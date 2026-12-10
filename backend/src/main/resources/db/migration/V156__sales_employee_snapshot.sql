-- Business ownership now carries an employee snapshot alongside the login
-- user. user_id remains the technical identity; employee_* is the reporting
-- and historical attribution dimension.

ALTER TABLE `crm_customer`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `owner_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_customer_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `crm_lead`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `owner_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_lead_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `crm_follow_up`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `owner_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_follow_up_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `sal_contract`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `owner_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_contract_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `sal_receipt_record`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `received_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_receipt_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `fin_commission`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `user_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_commission_employee` (`tenant_id`, `employee_id`, `period`);

UPDATE `crm_customer` c
JOIN `hr_employee` e
  ON e.`tenant_id` = c.`tenant_id` AND e.`user_id` = c.`owner_id` AND e.`deleted_at` IS NULL
SET c.`employee_id` = e.`id`, c.`employee_no` = e.`employee_no`,
    c.`employee_name` = e.`name`, c.`employee_dept_id` = e.`dept_id`
WHERE c.`employee_id` IS NULL;

UPDATE `crm_lead` l
JOIN `hr_employee` e
  ON e.`tenant_id` = l.`tenant_id` AND e.`user_id` = l.`owner_id` AND e.`deleted_at` IS NULL
SET l.`employee_id` = e.`id`, l.`employee_no` = e.`employee_no`,
    l.`employee_name` = e.`name`, l.`employee_dept_id` = e.`dept_id`
WHERE l.`employee_id` IS NULL;

UPDATE `crm_follow_up` f
JOIN `hr_employee` e
  ON e.`tenant_id` = f.`tenant_id` AND e.`user_id` = f.`owner_id` AND e.`deleted_at` IS NULL
SET f.`employee_id` = e.`id`, f.`employee_no` = e.`employee_no`,
    f.`employee_name` = e.`name`, f.`employee_dept_id` = e.`dept_id`
WHERE f.`employee_id` IS NULL;

UPDATE `sal_contract` s
JOIN `hr_employee` e
  ON e.`tenant_id` = s.`tenant_id` AND e.`user_id` = s.`owner_id` AND e.`deleted_at` IS NULL
SET s.`employee_id` = e.`id`, s.`employee_no` = e.`employee_no`,
    s.`employee_name` = e.`name`, s.`employee_dept_id` = e.`dept_id`
WHERE s.`employee_id` IS NULL;

UPDATE `sal_receipt_record` r
JOIN `hr_employee` e
  ON e.`tenant_id` = r.`tenant_id` AND e.`user_id` = r.`received_by` AND e.`deleted_at` IS NULL
SET r.`employee_id` = e.`id`, r.`employee_no` = e.`employee_no`,
    r.`employee_name` = e.`name`, r.`employee_dept_id` = e.`dept_id`
WHERE r.`employee_id` IS NULL;

UPDATE `fin_commission` c
JOIN `hr_employee` e
  ON e.`tenant_id` = c.`tenant_id` AND e.`user_id` = c.`user_id` AND e.`deleted_at` IS NULL
SET c.`employee_id` = e.`id`, c.`employee_no` = e.`employee_no`,
    c.`employee_name` = e.`name`, c.`employee_dept_id` = e.`dept_id`
WHERE c.`employee_id` IS NULL;
