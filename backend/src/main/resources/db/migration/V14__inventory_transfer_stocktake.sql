-- M2-03 transfers and stocktakes.

CREATE TABLE `inv_transfer` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `code`              VARCHAR(50)   NOT NULL,
    `from_warehouse_id` BIGINT        NOT NULL,
    `to_warehouse_id`   BIGINT        NOT NULL,
    `biz_date`          DATE          NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_transfer_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_transfer_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `transfer_id`  BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `product_name` VARCHAR(200)  NOT NULL,
    `unit`         VARCHAR(20)   NULL,
    `quantity`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_transfer_item_doc` (`tenant_id`, `transfer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stocktake` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `code`           VARCHAR(50)   NOT NULL,
    `warehouse_id`   BIGINT        NOT NULL,
    `biz_date`       DATE          NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `diff_quantity`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stocktake_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stocktake_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `stocktake_id` BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `product_name` VARCHAR(200)  NOT NULL,
    `unit`         VARCHAR(20)   NULL,
    `book_qty`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `actual_qty`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `diff_qty`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_stocktake_item_doc` (`tenant_id`, `stocktake_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(608, 1, 'TRANSFER', '调拨单编号', 'DB', '', 6, 'NEVER', 0, '', 1),
(609, 1, 'STOCKTAKE', '盘点单编号', 'PD', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(4330, 1, 4000, 'inventory_transfer',  '调拨单', 'C', '/inventory/transfer',  'view.inventory_transfer',  NULL, 'inv:transfer:query',  'carbon:arrow-right', 6, 1, 1, 0, 1),
(4340, 1, 4000, 'inventory_stocktake', '盘点单', 'C', '/inventory/stocktake', 'view.inventory_stocktake', NULL, 'inv:stocktake:query', 'carbon:list-checked', 7, 1, 1, 0, 1),
(4420, 1, 4330, 'inventory_transfer_query',   '查询', 'F', '', '', NULL, 'inv:transfer:query',   NULL, 1, 0, 0, 0, 1),
(4421, 1, 4330, 'inventory_transfer_create',  '新增', 'F', '', '', NULL, 'inv:transfer:create',  NULL, 2, 0, 0, 0, 1),
(4422, 1, 4330, 'inventory_transfer_update',  '修改', 'F', '', '', NULL, 'inv:transfer:update',  NULL, 3, 0, 0, 0, 1),
(4423, 1, 4330, 'inventory_transfer_delete',  '删除', 'F', '', '', NULL, 'inv:transfer:delete',  NULL, 4, 0, 0, 0, 1),
(4424, 1, 4330, 'inventory_transfer_confirm', '确认调拨', 'F', '', '', NULL, 'inv:transfer:confirm', NULL, 5, 0, 0, 0, 1),
(4430, 1, 4340, 'inventory_stocktake_query',   '查询', 'F', '', '', NULL, 'inv:stocktake:query',   NULL, 1, 0, 0, 0, 1),
(4431, 1, 4340, 'inventory_stocktake_create',  '新增', 'F', '', '', NULL, 'inv:stocktake:create',  NULL, 2, 0, 0, 0, 1),
(4432, 1, 4340, 'inventory_stocktake_update',  '修改', 'F', '', '', NULL, 'inv:stocktake:update',  NULL, 3, 0, 0, 0, 1),
(4433, 1, 4340, 'inventory_stocktake_delete',  '删除', 'F', '', '', NULL, 'inv:stocktake:delete',  NULL, 4, 0, 0, 0, 1),
(4434, 1, 4340, 'inventory_stocktake_confirm', '确认盘点', 'F', '', '', NULL, 'inv:stocktake:confirm', NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 5, 6)
  AND m.`id` IN (4330, 4340, 4420, 4421, 4422, 4423, 4424, 4430, 4431, 4432, 4433, 4434);
