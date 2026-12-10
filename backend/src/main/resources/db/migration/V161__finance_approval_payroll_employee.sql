-- Employee snapshot for expenses, approval instances and payroll.

ALTER TABLE `fin_expense`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `applicant_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_expense_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `sys_approval_instance`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `applicant_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_approval_instance_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `hr_payroll`
    ADD COLUMN `employee_id` BIGINT NULL AFTER `user_id`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_payroll_employee` (`tenant_id`, `employee_id`, `period`);

UPDATE `fin_expense` x
JOIN `hr_employee` e
  ON e.`tenant_id` = x.`tenant_id` AND e.`user_id` = x.`applicant_id` AND e.`deleted_at` IS NULL
SET x.`employee_id` = e.`id`, x.`employee_no` = e.`employee_no`,
    x.`employee_name` = e.`name`, x.`employee_dept_id` = e.`dept_id`
WHERE x.`employee_id` IS NULL;

UPDATE `sys_approval_instance` x
JOIN `hr_employee` e
  ON e.`tenant_id` = x.`tenant_id` AND e.`user_id` = x.`applicant_id` AND e.`deleted_at` IS NULL
SET x.`employee_id` = e.`id`, x.`employee_no` = e.`employee_no`,
    x.`employee_name` = e.`name`, x.`employee_dept_id` = e.`dept_id`
WHERE x.`employee_id` IS NULL;

UPDATE `hr_payroll` x
JOIN `hr_employee` e
  ON e.`tenant_id` = x.`tenant_id` AND e.`user_id` = x.`user_id` AND e.`deleted_at` IS NULL
SET x.`employee_id` = e.`id`, x.`employee_no` = e.`employee_no`,
    x.`employee_name` = e.`name`, x.`employee_dept_id` = e.`dept_id`
WHERE x.`employee_id` IS NULL;
