-- Location-level stock for stock-in/out documents and movement trace.

ALTER TABLE `inv_stock_in`
    ADD COLUMN `location_id` BIGINT NULL AFTER `warehouse_id`,
    ADD KEY `idx_stock_in_location` (`tenant_id`, `location_id`);

ALTER TABLE `inv_stock_out`
    ADD COLUMN `location_id` BIGINT NULL AFTER `warehouse_id`,
    ADD KEY `idx_stock_out_location` (`tenant_id`, `location_id`);

ALTER TABLE `inv_inventory_transaction`
    ADD COLUMN `location_id` BIGINT NULL AFTER `warehouse_id`,
    ADD KEY `idx_stock_tx_location` (`tenant_id`, `location_id`);

CREATE TABLE `inv_location_stock` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL DEFAULT 1,
    `product_id`   BIGINT       NOT NULL,
    `warehouse_id` BIGINT       NOT NULL,
    `location_id`  BIGINT       NOT NULL,
    `quantity`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_location_stock` (`tenant_id`, `product_id`, `warehouse_id`, `location_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
