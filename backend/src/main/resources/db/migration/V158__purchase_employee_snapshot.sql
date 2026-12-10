-- Purchase orders and returns gain a creator and the same employee snapshot
-- used by the sales chain. Historical rows stay without creator because the
-- old schema did not store one.

ALTER TABLE `pur_order`
    ADD COLUMN `created_by` BIGINT NULL AFTER `company_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_pur_order_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `pur_return`
    ADD COLUMN `created_by` BIGINT NULL AFTER `purchase_order_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_pur_return_employee` (`tenant_id`, `employee_id`);
