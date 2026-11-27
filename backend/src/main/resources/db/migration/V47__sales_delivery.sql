-- M10-02 sales delivery and actual cost linkage.

ALTER TABLE `sal_contract_item`
    ADD COLUMN `delivered_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `quantity`;

ALTER TABLE `sal_contract`
    ADD COLUMN `delivered_cost_amount` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `cost_amount`;

CREATE TABLE `sal_delivery` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `code`           VARCHAR(50)   NOT NULL,
    `contract_id`    BIGINT        NOT NULL,
    `warehouse_id`   BIGINT        NOT NULL,
    `delivery_date`  DATE          NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_cost`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_delivery_tenant_code` (`tenant_id`, `code`),
    KEY `idx_delivery_contract` (`tenant_id`, `contract_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sal_delivery_item` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `delivery_id`     BIGINT        NOT NULL,
    `contract_item_id` BIGINT       NOT NULL,
    `product_id`      BIGINT        NULL,
    `product_name`    VARCHAR(200)  NOT NULL,
    `unit`            VARCHAR(20)   NULL,
    `quantity`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`          DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_cost`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `cost_amount`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`          VARCHAR(255)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_delivery_item_doc` (`tenant_id`, `delivery_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(618, 1, 'DELIVERY', '销售出库单编号', 'XC', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(3800, 1, 3000, 'sales_delivery', '销售出库', 'C', '/sales/delivery', 'view.sales_delivery', NULL, 'sal:delivery:query', 'carbon:delivery-truck', 6, 1, 1, 0, 1),
(3810, 1, 3800, 'sales_delivery_query',   '查询',   'F', '', '', NULL, 'sal:delivery:query',   NULL, 1, 0, 0, 0, 1),
(3811, 1, 3800, 'sales_delivery_create',  '新增',   'F', '', '', NULL, 'sal:delivery:create',  NULL, 2, 0, 0, 0, 1),
(3812, 1, 3800, 'sales_delivery_update',  '修改',   'F', '', '', NULL, 'sal:delivery:update',  NULL, 3, 0, 0, 0, 1),
(3813, 1, 3800, 'sales_delivery_delete',  '删除',   'F', '', '', NULL, 'sal:delivery:delete',  NULL, 4, 0, 0, 0, 1),
(3814, 1, 3800, 'sales_delivery_confirm', '确认出库', 'F', '', '', NULL, 'sal:delivery:confirm', NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 6)
  AND m.`id` IN (3800, 3810, 3811, 3812, 3813, 3814);
