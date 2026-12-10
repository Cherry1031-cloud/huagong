-- Creator and employee snapshot for inventory stock documents.

ALTER TABLE `inv_stock_in`
    ADD COLUMN `created_by` BIGINT NULL AFTER `warehouse_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_stock_in_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `inv_stock_out`
    ADD COLUMN `created_by` BIGINT NULL AFTER `warehouse_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_stock_out_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `inv_transfer`
    ADD COLUMN `created_by` BIGINT NULL AFTER `to_warehouse_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_transfer_employee` (`tenant_id`, `employee_id`);

ALTER TABLE `inv_stocktake`
    ADD COLUMN `created_by` BIGINT NULL AFTER `warehouse_id`,
    ADD COLUMN `employee_id` BIGINT NULL AFTER `created_by`,
    ADD COLUMN `employee_no` VARCHAR(50) NULL AFTER `employee_id`,
    ADD COLUMN `employee_name` VARCHAR(100) NULL AFTER `employee_no`,
    ADD COLUMN `employee_dept_id` BIGINT NULL AFTER `employee_name`,
    ADD KEY `idx_stocktake_employee` (`tenant_id`, `employee_id`);
