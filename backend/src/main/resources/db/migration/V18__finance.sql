-- M4 finance: payables and payment records.

CREATE TABLE `fin_payable` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `purchase_order_id` BIGINT        NOT NULL,
    `order_code`        VARCHAR(50)   NOT NULL,
    `supplier_id`       BIGINT        NOT NULL,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `paid_amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `due_date`          DATE          NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'UNPAID',
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payable_order` (`tenant_id`, `purchase_order_id`),
    KEY `idx_payable_supplier` (`tenant_id`, `supplier_id`),
    KEY `idx_payable_due` (`tenant_id`, `due_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_payment_record` (
    `id`         BIGINT        NOT NULL,
    `tenant_id`  BIGINT        NOT NULL DEFAULT 1,
    `payable_id` BIGINT        NOT NULL,
    `amount`     DECIMAL(18,4) NOT NULL,
    `pay_date`   DATE          NULL,
    `method`     VARCHAR(20)   NULL,
    `remark`     VARCHAR(500)  NULL,
    `created_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)   NULL,
    `version`    INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_payment_payable` (`tenant_id`, `payable_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6000, 1, 0,    'finance',            '财务管理', 'M', '/finance',             'layout.base',            NULL, NULL,                     'carbon:currency-yen', 6, 1, 1, 0, 1),
(6100, 1, 6000, 'finance_receivable', '应收管理', 'C', '/finance/receivable',  'view.finance_receivable', NULL, 'fin:receivable:query',   'carbon:receipt',      1, 1, 1, 0, 1),
(6200, 1, 6000, 'finance_payable',    '应付管理', 'C', '/finance/payable',     'view.finance_payable',    NULL, 'fin:payable:query',      'carbon:money',        2, 1, 1, 0, 1),
(6110, 1, 6100, 'finance_receivable_query',   '查询', 'F', '', '', NULL, 'fin:receivable:query',   NULL, 1, 0, 0, 0, 1),
(6111, 1, 6100, 'finance_receivable_receive', '收款', 'F', '', '', NULL, 'fin:receivable:receive', NULL, 2, 0, 0, 0, 1),
(6210, 1, 6200, 'finance_payable_query', '查询', 'F', '', '', NULL, 'fin:payable:query', NULL, 1, 0, 0, 0, 1),
(6211, 1, 6200, 'finance_payable_pay',   '付款', 'F', '', '', NULL, 'fin:payable:pay',   NULL, 2, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6000, 6100, 6200, 6110, 6111, 6210, 6211);
