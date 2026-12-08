-- Company dimension for inventory documents and warehouses.
-- Existing rows are assigned to each tenant's default company; warehouses are
-- company-owned, so stock balances are naturally partitioned by warehouse.

ALTER TABLE `inv_warehouse`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_warehouse_company` (`tenant_id`, `company_id`);

ALTER TABLE `inv_stock_in`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_stock_in_company` (`tenant_id`, `company_id`);

ALTER TABLE `inv_stock_out`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_stock_out_company` (`tenant_id`, `company_id`);

ALTER TABLE `inv_transfer`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_transfer_company` (`tenant_id`, `company_id`);

ALTER TABLE `inv_stocktake`
    ADD COLUMN `company_id` BIGINT NULL AFTER `tenant_id`,
    ADD KEY `idx_stocktake_company` (`tenant_id`, `company_id`);

UPDATE `inv_warehouse` w
JOIN `sys_company` c ON c.`tenant_id` = w.`tenant_id` AND c.`is_default` = 1
SET w.`company_id` = c.`id`
WHERE w.`company_id` IS NULL;

UPDATE `inv_stock_in` d
JOIN `sys_company` c ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id`
WHERE d.`company_id` IS NULL;

UPDATE `inv_stock_out` d
JOIN `sys_company` c ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id`
WHERE d.`company_id` IS NULL;

UPDATE `inv_transfer` d
JOIN `sys_company` c ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id`
WHERE d.`company_id` IS NULL;

UPDATE `inv_stocktake` d
JOIN `sys_company` c ON c.`tenant_id` = d.`tenant_id` AND c.`is_default` = 1
SET d.`company_id` = c.`id`
WHERE d.`company_id` IS NULL;
