-- Serial number (SN) tracking for stock-in/out.

ALTER TABLE `inv_stock_in_item`
    ADD COLUMN `serial_nos` VARCHAR(2000) NULL AFTER `batch_no`;

ALTER TABLE `inv_stock_out_item`
    ADD COLUMN `serial_nos` VARCHAR(2000) NULL AFTER `batch_no`;

CREATE TABLE `inv_serial_number` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL DEFAULT 1,
    `company_id`    BIGINT       NULL,
    `product_id`    BIGINT       NOT NULL,
    `warehouse_id`  BIGINT       NOT NULL,
    `serial_no`     VARCHAR(100) NOT NULL,
    `batch_no`      VARCHAR(50)  NULL,
    `status`        VARCHAR(20)  NOT NULL DEFAULT 'IN_STOCK',
    `stock_in_id`   BIGINT       NULL,
    `stock_out_id`  BIGINT       NULL,
    `customer_id`   BIGINT       NULL,
    `inbound_at`    DATETIME(3)  NULL,
    `outbound_at`   DATETIME(3)  NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)  NULL,
    `version`       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_serial_product_no` (`tenant_id`, `product_id`, `serial_no`),
    KEY `idx_serial_status` (`tenant_id`, `warehouse_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
