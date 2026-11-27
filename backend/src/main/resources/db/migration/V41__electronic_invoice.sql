-- M17-02b-1 electronic invoice register (local ledger).

CREATE TABLE `fin_einvoice` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `invoice_id`       BIGINT        NOT NULL,
    `invoice_no`       VARCHAR(50)   NOT NULL,
    `einvoice_no`      VARCHAR(50)   NOT NULL,
    `buyer_name`       VARCHAR(200)  NOT NULL,
    `buyer_tax_no`     VARCHAR(64)   NULL,
    `seller_name`      VARCHAR(200)  NOT NULL,
    `seller_tax_no`    VARCHAR(64)   NULL,
    `currency`         VARCHAR(10)   NOT NULL DEFAULT 'CNY',
    `amount_excl_tax`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `tax_amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `base_total_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`           VARCHAR(20)   NOT NULL DEFAULT 'ISSUED',
    `issued_at`        DATETIME(3)   NULL,
    `issued_by`        BIGINT        NULL,
    `remark`           VARCHAR(500)  NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_einvoice_invoice` (`tenant_id`, `invoice_id`),
    KEY `idx_einvoice_no` (`tenant_id`, `einvoice_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(617, 1, 'EINVOICE', '电子发票编号', 'EI', '', 8, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6980, 1, 6000, 'finance_einvoices', '电子发票', 'C', '/finance/einvoices', 'view.finance_einvoices', NULL, 'fin:einvoice:query', 'carbon:document-export', 11, 1, 1, 0, 1),
(6981, 1, 6980, 'finance_einvoice_query', '查询', 'F', '', '', NULL, 'fin:einvoice:query',  NULL, 1, 0, 0, 0, 1),
(6982, 1, 6980, 'finance_einvoice_issue', '开具', 'F', '', '', NULL, 'fin:einvoice:issue',  NULL, 2, 0, 0, 0, 1),
(6983, 1, 6980, 'finance_einvoice_void',  '作废', 'F', '', '', NULL, 'fin:einvoice:void',   NULL, 3, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6980, 6981, 6982, 6983);
