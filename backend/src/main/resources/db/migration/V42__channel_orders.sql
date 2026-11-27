-- M17-02b-2 e-commerce channel order import.

CREATE TABLE `sal_channel_order` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `channel`       VARCHAR(20)   NOT NULL DEFAULT 'OTHER',
    `external_no`   VARCHAR(64)   NOT NULL,
    `customer_id`   BIGINT        NOT NULL,
    `customer_name` VARCHAR(200)  NOT NULL,
    `order_date`    DATE          NULL,
    `total_amount`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`        VARCHAR(20)   NOT NULL DEFAULT 'IMPORTED',
    `contract_id`   BIGINT        NULL,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_channel_order_no` (`tenant_id`, `external_no`),
    KEY `idx_channel_order_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sal_channel_order_item` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `channel_order_id` BIGINT        NOT NULL,
    `product_name`     VARCHAR(200)  NOT NULL,
    `quantity`         DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`           DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`           VARCHAR(255)  NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_channel_order_item_doc` (`tenant_id`, `channel_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(3700, 1, 3000, 'sales_channel_orders', '渠道订单', 'C', '/sales/channel-orders', 'view.sales_channel_orders', NULL, 'sal:channel:query', 'carbon:shopping-cart', 5, 1, 1, 0, 1),
(3710, 1, 3700, 'sales_channel_query',   '查询', 'F', '', '', NULL, 'sal:channel:query',   NULL, 1, 0, 0, 0, 1),
(3711, 1, 3700, 'sales_channel_import',  '导入', 'F', '', '', NULL, 'sal:channel:import',  NULL, 2, 0, 0, 0, 1),
(3712, 1, 3700, 'sales_channel_convert', '转合同', 'F', '', '', NULL, 'sal:channel:convert', NULL, 3, 0, 0, 0, 1),
(3713, 1, 3700, 'sales_channel_delete',  '删除', 'F', '', '', NULL, 'sal:channel:delete',  NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4)
  AND m.`id` IN (3700, 3710, 3711, 3712, 3713);
