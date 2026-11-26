-- M14-03 sales quotations and price policies.

CREATE TABLE `sal_quotation` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `code`             VARCHAR(50)   NOT NULL,
    `customer_id`      BIGINT        NOT NULL,
    `title`            VARCHAR(200)  NOT NULL,
    `status`           VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `valid_until`      DATE          NULL,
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
    `remark`           VARCHAR(1000) NULL,
    `contract_id`      BIGINT        NULL,
    `converted_at`     DATETIME(3)   NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_quotation_tenant_code` (`tenant_id`, `code`),
    KEY `idx_quotation_customer` (`tenant_id`, `customer_id`),
    KEY `idx_quotation_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sal_quotation_item` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `quotation_id`     BIGINT        NOT NULL,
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
    `remark`           VARCHAR(255)  NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_quotation_item_doc` (`tenant_id`, `quotation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sal_price_policy` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `name`          VARCHAR(100)  NOT NULL,
    `customer_id`   BIGINT        NULL,
    `product_id`    BIGINT        NULL,
    `discount_rate` DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `min_quantity`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `priority`      INT           NOT NULL DEFAULT 0,
    `start_date`    DATE          NULL,
    `end_date`      DATE          NULL,
    `status`        INT           NOT NULL DEFAULT 1,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_price_policy_customer` (`tenant_id`, `customer_id`),
    KEY `idx_price_policy_product` (`tenant_id`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(614, 1, 'QUOTATION', '报价单编号', 'BJ', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(3500, 1, 3000, 'sales_quotation', '销售报价', 'C', '/sales/quotation', 'view.sales_quotation', NULL, 'sal:quotation:query', 'carbon:receipt', 3, 1, 1, 0, 1),
(3510, 1, 3500, 'sales_quotation_query',   '查询',   'F', '', '', NULL, 'sal:quotation:query',   NULL, 1, 0, 0, 0, 1),
(3511, 1, 3500, 'sales_quotation_create',  '新增',   'F', '', '', NULL, 'sal:quotation:create',  NULL, 2, 0, 0, 0, 1),
(3512, 1, 3500, 'sales_quotation_update',  '修改',   'F', '', '', NULL, 'sal:quotation:update',  NULL, 3, 0, 0, 0, 1),
(3513, 1, 3500, 'sales_quotation_delete',  '删除',   'F', '', '', NULL, 'sal:quotation:delete',  NULL, 4, 0, 0, 0, 1),
(3514, 1, 3500, 'sales_quotation_status',  '状态流转', 'F', '', '', NULL, 'sal:quotation:status', NULL, 5, 0, 0, 0, 1),
(3600, 1, 3000, 'sales_price_policy', '价格策略', 'C', '/sales/price-policy', 'view.sales_price_policy', NULL, 'sal:price:query', 'carbon:tag', 4, 1, 1, 0, 1),
(3610, 1, 3600, 'sales_price_query',  '查询', 'F', '', '', NULL, 'sal:price:query',  NULL, 1, 0, 0, 0, 1),
(3611, 1, 3600, 'sales_price_create', '新增', 'F', '', '', NULL, 'sal:price:create', NULL, 2, 0, 0, 0, 1),
(3612, 1, 3600, 'sales_price_update', '修改', 'F', '', '', NULL, 'sal:price:update', NULL, 3, 0, 0, 0, 1),
(3613, 1, 3600, 'sales_price_delete', '删除', 'F', '', '', NULL, 'sal:price:delete', NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4)
  AND m.`id` IN (3500, 3510, 3511, 3512, 3513, 3514, 3600, 3610, 3611, 3612, 3613);
