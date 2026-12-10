-- Extend the employee attribution snapshot to quotations and after-sales.

ALTER TABLE `sal_quotation`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `owner_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_quotation_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `sal_after_sale`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `owner_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_after_sale_employee` (`tenant_id`, `employee_id`);

UPDATE `sal_quotation` q
JOIN `hr_employee` e
  ON e.`tenant_id` = q.`tenant_id` AND e.`user_id` = q.`owner_id` AND e.`deleted_at` IS NULL
SET q.`employee_id` = e.`id`, q.`employee_no` = e.`employee_no`,
    q.`employee_name` = e.`name`, q.`employee_dept_id` = e.`dept_id`
WHERE q.`employee_id` IS NULL;

UPDATE `sal_after_sale` a
JOIN `hr_employee` e
  ON e.`tenant_id` = a.`tenant_id` AND e.`user_id` = a.`owner_id` AND e.`deleted_at` IS NULL
SET a.`employee_id` = e.`id`, a.`employee_no` = e.`employee_no`,
    a.`employee_name` = e.`name`, a.`employee_dept_id` = e.`dept_id`
WHERE a.`employee_id` IS NULL;
