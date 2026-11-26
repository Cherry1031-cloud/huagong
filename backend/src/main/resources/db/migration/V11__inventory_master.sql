-- M2-01 product and warehouse master data.

CREATE TABLE `inv_product` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `code`            VARCHAR(50)   NOT NULL,
    `name`            VARCHAR(200)  NOT NULL,
    `spec`            VARCHAR(100)  NULL,
    `category`        VARCHAR(50)   NULL,
    `unit`            VARCHAR(20)   NULL,
    `barcode`         VARCHAR(100)  NULL,
    `purchase_price`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `sale_price`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `safety_stock`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`          TINYINT       NOT NULL DEFAULT 1,
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_product_tenant_code` (`tenant_id`, `code`),
    KEY `idx_product_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_warehouse` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `code`        VARCHAR(50)  NOT NULL,
    `name`        VARCHAR(100) NOT NULL,
    `address`     VARCHAR(255) NULL,
    `manager`     VARCHAR(64)  NULL,
    `phone`       VARCHAR(32)  NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `remark`      VARCHAR(500) NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_warehouse_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(605, 1, 'PRODUCT', '产品编号', 'CP', '', 5, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(4000, 1, 0,    'inventory',                 '库存管理', 'M', '/inventory',          'layout.base',          NULL, NULL,                    'carbon:warehouse', 4, 1, 1, 0, 1),
(4100, 1, 4000, 'inv_product',               '产品列表', 'C', '/inventory/product',  'view.inv_product',     NULL, 'inv:product:query',     'carbon:product',   1, 1, 1, 0, 1),
(4110, 1, 4000, 'inv_warehouse',             '仓库管理', 'C', '/inventory/warehouse', 'view.inv_warehouse',  NULL, 'inv:warehouse:query',   'carbon:building',  2, 1, 1, 0, 1),
(4200, 1, 4100, 'inv_product_query',         '查询',     'F', '', '', NULL, 'inv:product:query',   NULL, 1, 0, 0, 0, 1),
(4201, 1, 4100, 'inv_product_create',        '新增',     'F', '', '', NULL, 'inv:product:create',  NULL, 2, 0, 0, 0, 1),
(4202, 1, 4100, 'inv_product_update',        '修改',     'F', '', '', NULL, 'inv:product:update',  NULL, 3, 0, 0, 0, 1),
(4203, 1, 4100, 'inv_product_delete',        '删除',     'F', '', '', NULL, 'inv:product:delete',  NULL, 4, 0, 0, 0, 1),
(4210, 1, 4110, 'inv_warehouse_query',       '查询',     'F', '', '', NULL, 'inv:warehouse:query',  NULL, 1, 0, 0, 0, 1),
(4211, 1, 4110, 'inv_warehouse_create',      '新增',     'F', '', '', NULL, 'inv:warehouse:create', NULL, 2, 0, 0, 0, 1),
(4212, 1, 4110, 'inv_warehouse_update',      '修改',     'F', '', '', NULL, 'inv:warehouse:update', NULL, 3, 0, 0, 0, 1),
(4213, 1, 4110, 'inv_warehouse_delete',      '删除',     'F', '', '', NULL, 'inv:warehouse:delete', NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 5, 6)
  AND m.`id` IN (4000, 4100, 4110, 4200, 4201, 4202, 4203, 4210, 4211, 4212, 4213);
