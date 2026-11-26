-- M2-02 stock in/out, balances and ledger.

CREATE TABLE `inv_inventory` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `product_id`   BIGINT        NOT NULL,
    `warehouse_id` BIGINT        NOT NULL,
    `quantity`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inventory_product_warehouse` (`tenant_id`, `product_id`, `warehouse_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_inventory_transaction` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `product_id`   BIGINT        NOT NULL,
    `warehouse_id` BIGINT        NOT NULL,
    `biz_type`     VARCHAR(20)   NOT NULL,
    `biz_id`       BIGINT        NULL,
    `biz_no`       VARCHAR(50)   NULL,
    `direction`    VARCHAR(10)   NOT NULL,
    `quantity`     DECIMAL(18,4) NOT NULL,
    `before_qty`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `after_qty`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `occurred_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_stock_tx_product` (`tenant_id`, `product_id`, `warehouse_id`),
    KEY `idx_stock_tx_time` (`tenant_id`, `occurred_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_in` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `code`            VARCHAR(50)   NOT NULL,
    `warehouse_id`    BIGINT        NOT NULL,
    `biz_date`        DATE          NULL,
    `status`          VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stock_in_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_in_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `stock_in_id`  BIGINT        NOT NULL,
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
    KEY `idx_stock_in_item_doc` (`tenant_id`, `stock_in_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_out` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `code`            VARCHAR(50)   NOT NULL,
    `warehouse_id`    BIGINT        NOT NULL,
    `biz_date`        DATE          NULL,
    `status`          VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stock_out_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_out_item` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `stock_out_id`  BIGINT        NOT NULL,
    `product_id`    BIGINT        NOT NULL,
    `product_name`  VARCHAR(200)  NOT NULL,
    `unit`          VARCHAR(20)   NULL,
    `quantity`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`        VARCHAR(255)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_stock_out_item_doc` (`tenant_id`, `stock_out_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(606, 1, 'STOCK_IN', '入库单编号', 'RK', '', 6, 'NEVER', 0, '', 1),
(607, 1, 'STOCK_OUT', '出库单编号', 'CK', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(4300, 1, 4000, 'inventory_stockin',   '入库单',   'C', '/inventory/stock-in',  'view.inventory_stockin',  NULL, 'inv:stockin:query',  'carbon:arrow-down', 3, 1, 1, 0, 1),
(4310, 1, 4000, 'inventory_stockout',  '出库单',   'C', '/inventory/stock-out', 'view.inventory_stockout', NULL, 'inv:stockout:query', 'carbon:arrow-up',   4, 1, 1, 0, 1),
(4320, 1, 4000, 'inventory_stock',     '库存查询', 'C', '/inventory/stock',     'view.inventory_stock',    NULL, 'inv:stock:query',    'carbon:chart-line', 5, 1, 1, 0, 1),
(4400, 1, 4300, 'inventory_stockin_query',   '查询', 'F', '', '', NULL, 'inv:stockin:query',  NULL, 1, 0, 0, 0, 1),
(4401, 1, 4300, 'inventory_stockin_create',  '新增', 'F', '', '', NULL, 'inv:stockin:create', NULL, 2, 0, 0, 0, 1),
(4402, 1, 4300, 'inventory_stockin_update',  '修改', 'F', '', '', NULL, 'inv:stockin:update', NULL, 3, 0, 0, 0, 1),
(4403, 1, 4300, 'inventory_stockin_delete',  '删除', 'F', '', '', NULL, 'inv:stockin:delete', NULL, 4, 0, 0, 0, 1),
(4404, 1, 4300, 'inventory_stockin_confirm', '确认入库', 'F', '', '', NULL, 'inv:stockin:confirm', NULL, 5, 0, 0, 0, 1),
(4410, 1, 4310, 'inventory_stockout_query',   '查询', 'F', '', '', NULL, 'inv:stockout:query',  NULL, 1, 0, 0, 0, 1),
(4411, 1, 4310, 'inventory_stockout_create',  '新增', 'F', '', '', NULL, 'inv:stockout:create', NULL, 2, 0, 0, 0, 1),
(4412, 1, 4310, 'inventory_stockout_update',  '修改', 'F', '', '', NULL, 'inv:stockout:update', NULL, 3, 0, 0, 0, 1),
(4413, 1, 4310, 'inventory_stockout_delete',  '删除', 'F', '', '', NULL, 'inv:stockout:delete', NULL, 4, 0, 0, 0, 1),
(4414, 1, 4310, 'inventory_stockout_confirm', '确认出库', 'F', '', '', NULL, 'inv:stockout:confirm', NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 5, 6)
  AND m.`id` IN (4300, 4310, 4320, 4400, 4401, 4402, 4403, 4404, 4410, 4411, 4412, 4413, 4414);
