-- M3 purchase: suppliers and purchase orders.

CREATE TABLE `pur_supplier` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL DEFAULT 1,
    `code`       VARCHAR(50)  NOT NULL,
    `name`       VARCHAR(200) NOT NULL,
    `contact`    VARCHAR(50)  NULL,
    `phone`      VARCHAR(50)  NULL,
    `email`      VARCHAR(100) NULL,
    `address`    VARCHAR(500) NULL,
    `status`     INT          NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_supplier_tenant_code` (`tenant_id`, `code`),
    KEY `idx_supplier_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pur_order` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `code`            VARCHAR(50)   NOT NULL,
    `supplier_id`     BIGINT        NOT NULL,
    `order_date`      DATE          NULL,
    `expected_date`   DATE          NULL,
    `status`          VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `stock_in_id`     BIGINT        NULL,
    `stock_in_code`   VARCHAR(50)   NULL,
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_purchase_order_tenant_code` (`tenant_id`, `code`),
    KEY `idx_purchase_order_supplier` (`tenant_id`, `supplier_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pur_order_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `order_id`     BIGINT        NOT NULL,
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
    KEY `idx_purchase_order_item_doc` (`tenant_id`, `order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(610, 1, 'SUPPLIER', '供应商编号', 'GYS', '', 4, 'NEVER', 0, '', 1),
(611, 1, 'PURCHASE_ORDER', '采购订单编号', 'CG', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(5000, 1, 0,    'purchase',        '采购管理', 'M', '/purchase',          'layout.base',             NULL, NULL,                  'carbon:shopping-cart', 5, 1, 1, 0, 1),
(5100, 1, 5000, 'purchase_supplier', '供应商',   'C', '/purchase/supplier', 'view.purchase_supplier',  NULL, 'pur:supplier:query',  'carbon:user-multiple', 1, 1, 1, 0, 1),
(5200, 1, 5000, 'purchase_order',    '采购订单', 'C', '/purchase/order',    'view.purchase_order',     NULL, 'pur:order:query',     'carbon:document',      2, 1, 1, 0, 1),
(5110, 1, 5100, 'purchase_supplier_query',  '查询', 'F', '', '', NULL, 'pur:supplier:query',  NULL, 1, 0, 0, 0, 1),
(5111, 1, 5100, 'purchase_supplier_create', '新增', 'F', '', '', NULL, 'pur:supplier:create', NULL, 2, 0, 0, 0, 1),
(5112, 1, 5100, 'purchase_supplier_update', '修改', 'F', '', '', NULL, 'pur:supplier:update', NULL, 3, 0, 0, 0, 1),
(5113, 1, 5100, 'purchase_supplier_delete', '删除', 'F', '', '', NULL, 'pur:supplier:delete', NULL, 4, 0, 0, 0, 1),
(5210, 1, 5200, 'purchase_order_query',   '查询', 'F', '', '', NULL, 'pur:order:query',   NULL, 1, 0, 0, 0, 1),
(5211, 1, 5200, 'purchase_order_create',  '新增', 'F', '', '', NULL, 'pur:order:create',  NULL, 2, 0, 0, 0, 1),
(5212, 1, 5200, 'purchase_order_update',  '修改', 'F', '', '', NULL, 'pur:order:update',  NULL, 3, 0, 0, 0, 1),
(5213, 1, 5200, 'purchase_order_delete',  '删除', 'F', '', '', NULL, 'pur:order:delete',  NULL, 4, 0, 0, 0, 1),
(5214, 1, 5200, 'purchase_order_confirm', '确认', 'F', '', '', NULL, 'pur:order:confirm', NULL, 5, 0, 0, 0, 1),
(5215, 1, 5200, 'purchase_order_receive', '入库', 'F', '', '', NULL, 'pur:order:receive', NULL, 6, 0, 0, 0, 1),
(5216, 1, 5200, 'purchase_order_cancel',  '取消', 'F', '', '', NULL, 'pur:order:cancel',  NULL, 7, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 5, 6)
  AND m.`id` IN (5000, 5100, 5200, 5110, 5111, 5112, 5113, 5210, 5211, 5212, 5213, 5214, 5215, 5216);
