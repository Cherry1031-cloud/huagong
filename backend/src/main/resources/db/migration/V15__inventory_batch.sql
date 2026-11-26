-- M2-04 batch and expiry tracking.

ALTER TABLE `inv_stock_in_item`
    ADD COLUMN `batch_no`        VARCHAR(50) NULL AFTER `product_name`,
    ADD COLUMN `production_date` DATE        NULL AFTER `batch_no`,
    ADD COLUMN `expiry_date`     DATE        NULL AFTER `production_date`;

ALTER TABLE `inv_stock_out_item`
    ADD COLUMN `batch_no` VARCHAR(50) NULL AFTER `product_name`;

ALTER TABLE `inv_transfer_item`
    ADD COLUMN `batch_no` VARCHAR(50) NULL AFTER `product_name`;

ALTER TABLE `inv_inventory_transaction`
    ADD COLUMN `batch_no`    VARCHAR(50) NULL AFTER `biz_no`,
    ADD COLUMN `expiry_date` DATE        NULL AFTER `batch_no`;

CREATE TABLE `inv_stock_batch` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `product_id`      BIGINT        NOT NULL,
    `warehouse_id`    BIGINT        NOT NULL,
    `batch_no`        VARCHAR(50)   NOT NULL,
    `production_date` DATE          NULL,
    `expiry_date`     DATE          NULL,
    `quantity`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_batch_product_wh_no` (`tenant_id`, `product_id`, `warehouse_id`, `batch_no`),
    KEY `idx_batch_expiry` (`tenant_id`, `expiry_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(4350, 1, 4000, 'inventory_batch', '批次库存', 'C', '/inventory/batch', 'view.inventory_batch', NULL, 'inv:batch:query', 'carbon:batch-job', 8, 1, 1, 0, 1),
(4440, 1, 4350, 'inventory_batch_query', '查询', 'F', '', '', NULL, 'inv:batch:query', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 5, 6)
  AND m.`id` IN (4350, 4440);
