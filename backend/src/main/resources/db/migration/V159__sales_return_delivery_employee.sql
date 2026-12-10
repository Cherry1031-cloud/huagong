-- Creator and employee snapshot for sales returns and delivery notes.

ALTER TABLE `sal_return`
    ADD COLUMN `created_by` BIGINT NULL AFTER `warehouse_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_sal_return_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `sal_delivery`
    ADD COLUMN `created_by` BIGINT NULL AFTER `warehouse_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_sal_delivery_employee` (`tenant_id`, `employee_id`);
