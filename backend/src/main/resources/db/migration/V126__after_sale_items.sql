ALTER TABLE `sal_after_sale`
    ADD COLUMN `inventory_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' AFTER `status`;

CREATE TABLE `sal_after_sale_item` (
    `id`                   BIGINT        NOT NULL,
    `tenant_id`            BIGINT        NOT NULL DEFAULT 1,
    `after_sale_id`        BIGINT        NOT NULL,
    `product_id`           BIGINT        NOT NULL,
    `product_name`         VARCHAR(200)  NOT NULL,
    `quantity`             DECIMAL(18,4) NOT NULL,
    `warehouse_id`         BIGINT        NOT NULL,
    `location_id`          BIGINT        NULL,
    `batch_no`             VARCHAR(50)   NULL,
    `replacement_product_id` BIGINT      NULL,
    `replacement_quantity` DECIMAL(18,4) NULL,
    `stock_in_id`          BIGINT        NULL,
    `stock_out_id`         BIGINT        NULL,
    `created_at`           DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`           DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`           DATETIME(3)   NULL,
    `version`              INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_after_sale_item` (`tenant_id`, `after_sale_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
