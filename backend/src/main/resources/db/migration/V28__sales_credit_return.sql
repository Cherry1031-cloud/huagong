-- M14-01 customer credit limit control and M14-02 sales returns.

CREATE TABLE `sal_return` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `code`           VARCHAR(50)   NOT NULL,
    `customer_id`    BIGINT        NOT NULL,
    `contract_id`    BIGINT        NULL,
    `warehouse_id`   BIGINT        NOT NULL,
    `return_date`    DATE          NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `reason`         VARCHAR(255)  NULL,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sal_return_tenant_code` (`tenant_id`, `code`),
    KEY `idx_sal_return_customer` (`tenant_id`, `customer_id`),
    KEY `idx_sal_return_contract` (`tenant_id`, `contract_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sal_return_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `return_id`    BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `product_name` VARCHAR(200)  NOT NULL,
    `spec`         VARCHAR(100)  NULL,
    `unit`         VARCHAR(20)   NULL,
    `quantity`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `cost_price`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_sal_return_item_doc` (`tenant_id`, `return_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(613, 1, 'SALES_RETURN', '销售退货单编号', 'XT', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(3400, 1, 3000, 'sales_return', '销售退货', 'C', '/sales/return', 'view.sales_return', NULL, 'sal:return:query', 'carbon:undo', 2, 1, 1, 0, 1),
(3410, 1, 3400, 'sales_return_query',   '查询',     'F', '', '', NULL, 'sal:return:query',   NULL, 1, 0, 0, 0, 1),
(3411, 1, 3400, 'sales_return_create',  '新增',     'F', '', '', NULL, 'sal:return:create',  NULL, 2, 0, 0, 0, 1),
(3412, 1, 3400, 'sales_return_update',  '修改',     'F', '', '', NULL, 'sal:return:update',  NULL, 3, 0, 0, 0, 1),
(3413, 1, 3400, 'sales_return_delete',  '删除',     'F', '', '', NULL, 'sal:return:delete',  NULL, 4, 0, 0, 0, 1),
(3414, 1, 3400, 'sales_return_confirm', '确认退货', 'F', '', '', NULL, 'sal:return:confirm', NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4)
  AND m.`id` IN (3400, 3410, 3411, 3412, 3413, 3414);
