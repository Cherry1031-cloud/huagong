-- M7-03 opening receivables and payables.

ALTER TABLE `sal_payment_plan`
    MODIFY COLUMN `contract_id` BIGINT NULL,
    ADD COLUMN `source_type` VARCHAR(20) NOT NULL DEFAULT 'CONTRACT' AFTER `contract_id`,
    ADD COLUMN `customer_id` BIGINT NULL AFTER `source_type`,
    ADD COLUMN `source_no` VARCHAR(50) NULL AFTER `customer_id`,
    ADD KEY `idx_payment_plan_customer` (`tenant_id`, `customer_id`);

ALTER TABLE `fin_payable`
    MODIFY COLUMN `purchase_order_id` BIGINT NULL,
    ADD COLUMN `source_type` VARCHAR(20) NOT NULL DEFAULT 'PURCHASE' AFTER `purchase_order_id`,
    ADD KEY `idx_payable_source` (`tenant_id`, `source_type`);
