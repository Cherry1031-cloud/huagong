-- M1-03 sales contracts and items.

CREATE TABLE `sal_contract` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `code`             VARCHAR(50)   NOT NULL,
    `customer_id`      BIGINT        NOT NULL,
    `title`            VARCHAR(200)  NOT NULL,
    `type`             VARCHAR(20)   NOT NULL DEFAULT 'PRODUCT',
    `status`           VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `sign_date`        DATE          NULL,
    `start_date`       DATE          NULL,
    `end_date`         DATE          NULL,
    `owner_id`         BIGINT        NULL,
    `dept_id`          BIGINT        NULL,
    `currency`         VARCHAR(10)   NOT NULL DEFAULT 'CNY',
    `tax_rate`         DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `amount_excl_tax`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `tax_amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount_incl_tax`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `discount_amount`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `freight_amount`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `cost_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `gross_profit`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `payment_terms`    VARCHAR(255)  NULL,
    `delivery_address` VARCHAR(255)  NULL,
    `delivery_date`    DATE          NULL,
    `remark`           VARCHAR(1000) NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_contract_tenant_code` (`tenant_id`, `code`),
    KEY `idx_contract_customer` (`tenant_id`, `customer_id`),
    KEY `idx_contract_owner` (`tenant_id`, `owner_id`),
    KEY `idx_contract_dept` (`tenant_id`, `dept_id`),
    KEY `idx_contract_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sal_contract_item` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `contract_id`      BIGINT        NOT NULL,
    `line_no`          INT           NOT NULL DEFAULT 1,
    `product_id`       BIGINT        NULL,
    `product_name`     VARCHAR(200)  NOT NULL,
    `spec`             VARCHAR(100)  NULL,
    `unit`             VARCHAR(20)   NULL,
    `quantity`         DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `tax_rate`         DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `discount_rate`    DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `amount_incl_tax`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount_excl_tax`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `tax_amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `cost_price`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `cost_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `delivery_date`    DATE          NULL,
    `remark`           VARCHAR(255)  NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_contract_item_contract` (`tenant_id`, `contract_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(3000, 1, 0,    'sales',                  '销售管理', 'M', '/sales',         'layout.base',        NULL, NULL,                   'carbon:document', 3, 1, 1, 0, 1),
(3100, 1, 3000, 'sales_contract',         '合同列表', 'C', '/sales/contract', 'view.sales_contract', NULL, 'sal:contract:query',   'carbon:document-tasks', 1, 1, 1, 0, 1),
(3200, 1, 3100, 'sales_contract_query',   '查询',     'F', '',               '',                   NULL, 'sal:contract:query',   NULL, 1, 0, 0, 0, 1),
(3201, 1, 3100, 'sales_contract_create',  '新增',     'F', '',               '',                   NULL, 'sal:contract:create',  NULL, 2, 0, 0, 0, 1),
(3202, 1, 3100, 'sales_contract_update',  '修改',     'F', '',               '',                   NULL, 'sal:contract:update',  NULL, 3, 0, 0, 0, 1),
(3203, 1, 3100, 'sales_contract_delete',  '删除',     'F', '',               '',                   NULL, 'sal:contract:delete',  NULL, 4, 0, 0, 0, 1),
(3204, 1, 3100, 'sales_contract_status',  '状态流转', 'F', '',               '',                   NULL, 'sal:contract:status',  NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4)
  AND m.`id` IN (3000, 3100, 3200, 3201, 3202, 3203, 3204);
