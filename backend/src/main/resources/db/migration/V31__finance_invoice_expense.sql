-- M15-01 invoices and expense reimbursement.

CREATE TABLE `fin_invoice` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `direction`         VARCHAR(10)   NOT NULL,
    `invoice_type`      VARCHAR(20)   NOT NULL DEFAULT 'NORMAL',
    `invoice_code`      VARCHAR(50)   NULL,
    `invoice_no`        VARCHAR(50)   NOT NULL,
    `partner_id`        BIGINT        NOT NULL,
    `partner_name`      VARCHAR(200)  NOT NULL,
    `invoice_date`      DATE          NULL,
    `amount_excl_tax`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `tax_rate`          DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `tax_amount`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `contract_id`       BIGINT        NULL,
    `purchase_order_id` BIGINT        NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'NORMAL',
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_invoice_direction` (`tenant_id`, `direction`, `invoice_no`),
    KEY `idx_invoice_partner` (`tenant_id`, `partner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_expense` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `code`         VARCHAR(50)   NOT NULL,
    `applicant_id` BIGINT        NOT NULL,
    `dept_id`      BIGINT        NULL,
    `title`        VARCHAR(200)  NOT NULL,
    `expense_date` DATE          NULL,
    `total_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`       VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `payee`        VARCHAR(100)  NULL,
    `remark`       VARCHAR(500)  NULL,
    `submitted_at` DATETIME(3)   NULL,
    `approved_at`  DATETIME(3)   NULL,
    `paid_at`      DATETIME(3)   NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_expense_tenant_code` (`tenant_id`, `code`),
    KEY `idx_expense_applicant` (`tenant_id`, `applicant_id`),
    KEY `idx_expense_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_expense_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `expense_id`   BIGINT        NOT NULL,
    `expense_date` DATE          NULL,
    `category`     VARCHAR(50)   NULL,
    `amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_expense_item_doc` (`tenant_id`, `expense_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(615, 1, 'EXPENSE', '费用报销单编号', 'BX', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6600, 1, 6000, 'finance_invoice', '发票管理', 'C', '/finance/invoice', 'view.finance_invoice', NULL, 'fin:invoice:query', 'carbon:document-add', 3, 1, 1, 0, 1),
(6610, 1, 6600, 'finance_invoice_query',  '查询',   'F', '', '', NULL, 'fin:invoice:query',  NULL, 1, 0, 0, 0, 1),
(6611, 1, 6600, 'finance_invoice_create', '新增',   'F', '', '', NULL, 'fin:invoice:create', NULL, 2, 0, 0, 0, 1),
(6612, 1, 6600, 'finance_invoice_update', '修改作废', 'F', '', '', NULL, 'fin:invoice:update', NULL, 3, 0, 0, 0, 1),
(6613, 1, 6600, 'finance_invoice_delete', '删除',   'F', '', '', NULL, 'fin:invoice:delete', NULL, 4, 0, 0, 0, 1),
(6500, 1, 6000, 'finance_expense', '费用报销', 'C', '/finance/expense', 'view.finance_expense', NULL, 'fin:expense:query', 'carbon:wallet', 4, 1, 1, 0, 1),
(6510, 1, 6500, 'finance_expense_query',  '查询',   'F', '', '', NULL, 'fin:expense:query',  NULL, 1, 0, 0, 0, 1),
(6511, 1, 6500, 'finance_expense_create', '新增',   'F', '', '', NULL, 'fin:expense:create', NULL, 2, 0, 0, 0, 1),
(6512, 1, 6500, 'finance_expense_update', '修改',   'F', '', '', NULL, 'fin:expense:update', NULL, 3, 0, 0, 0, 1),
(6513, 1, 6500, 'finance_expense_delete', '删除',   'F', '', '', NULL, 'fin:expense:delete', NULL, 4, 0, 0, 0, 1),
(6514, 1, 6500, 'finance_expense_submit', '提交审批', 'F', '', '', NULL, 'fin:expense:submit', NULL, 5, 0, 0, 0, 1),
(6515, 1, 6500, 'finance_expense_pay',    '付款',   'F', '', '', NULL, 'fin:expense:pay',    NULL, 6, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6600, 6610, 6611, 6612, 6613);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 5, 6, 7)
  AND m.`id` IN (6500, 6510, 6511, 6512, 6513, 6514, 6515);
