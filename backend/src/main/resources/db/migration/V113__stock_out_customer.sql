-- Optional customer on manual sales stock-out so credit limits can be enforced.

ALTER TABLE `inv_stock_out`
    ADD COLUMN `customer_id` BIGINT NULL AFTER `warehouse_id`,
    ADD KEY `idx_stock_out_customer` (`tenant_id`, `customer_id`);
