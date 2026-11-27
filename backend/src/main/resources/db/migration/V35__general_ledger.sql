-- M15-02a general ledger: chart of accounts, vouchers and trial balance.

CREATE TABLE `fin_account` (
    `id`         BIGINT        NOT NULL,
    `tenant_id`  BIGINT        NOT NULL DEFAULT 1,
    `code`       VARCHAR(20)   NOT NULL,
    `name`       VARCHAR(100)  NOT NULL,
    `category`   VARCHAR(20)   NOT NULL,
    `direction`  VARCHAR(10)   NOT NULL,
    `parent_id`  BIGINT        NULL,
    `level`      INT           NOT NULL DEFAULT 1,
    `status`     INT           NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500)  NULL,
    `created_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)   NULL,
    `version`    INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_account_tenant_code` (`tenant_id`, `code`),
    KEY `idx_account_category` (`tenant_id`, `category`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_voucher` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `code`         VARCHAR(50)   NOT NULL,
    `voucher_date` DATE          NOT NULL,
    `period`       VARCHAR(7)    NOT NULL,
    `status`       VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `source_type`  VARCHAR(50)   NULL,
    `source_id`    BIGINT        NULL,
    `source_no`    VARCHAR(50)   NULL,
    `total_debit`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_credit` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(500)  NULL,
    `posted_at`    DATETIME(3)   NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_voucher_tenant_code` (`tenant_id`, `code`),
    KEY `idx_voucher_period` (`tenant_id`, `period`),
    KEY `idx_voucher_source` (`tenant_id`, `source_type`, `source_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_voucher_entry` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `voucher_id`   BIGINT        NOT NULL,
    `line_no`      INT           NOT NULL DEFAULT 1,
    `account_id`   BIGINT        NOT NULL,
    `account_code` VARCHAR(20)   NOT NULL,
    `account_name` VARCHAR(100)  NOT NULL,
    `summary`      VARCHAR(255)  NULL,
    `debit`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `credit`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_voucher_entry_doc` (`tenant_id`, `voucher_id`),
    KEY `idx_voucher_entry_account` (`tenant_id`, `account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `fin_account`
(`id`, `tenant_id`, `code`, `name`, `category`, `direction`, `parent_id`, `level`, `status`, `remark`) VALUES
(5001, 1, '1001', '库存现金',   'ASSET',     'DEBIT',  NULL, 1, 1, '期初科目'),
(5002, 1, '1002', '银行存款',   'ASSET',     'DEBIT',  NULL, 1, 1, '期初科目'),
(5003, 1, '1122', '应收账款',   'ASSET',     'DEBIT',  NULL, 1, 1, '期初科目'),
(5004, 1, '1405', '库存商品',   'ASSET',     'DEBIT',  NULL, 1, 1, '期初科目'),
(5005, 1, '2202', '应付账款',   'LIABILITY', 'CREDIT', NULL, 1, 1, '期初科目'),
(5006, 1, '2221', '应交税费',   'LIABILITY', 'CREDIT', NULL, 1, 1, '期初科目'),
(5007, 1, '4001', '实收资本',   'EQUITY',    'CREDIT', NULL, 1, 1, '期初科目'),
(5008, 1, '4103', '本年利润',   'EQUITY',    'CREDIT', NULL, 1, 1, '期初科目'),
(5009, 1, '6001', '主营业务收入', 'INCOME',  'CREDIT', NULL, 1, 1, '期初科目'),
(5010, 1, '6401', '主营业务成本', 'EXPENSE', 'DEBIT',  NULL, 1, 1, '期初科目'),
(5011, 1, '6601', '销售费用',   'EXPENSE',   'DEBIT',  NULL, 1, 1, '期初科目'),
(5012, 1, '6602', '管理费用',   'EXPENSE',   'DEBIT',  NULL, 1, 1, '期初科目'),
(5013, 1, '6603', '财务费用',   'EXPENSE',   'DEBIT',  NULL, 1, 1, '期初科目');

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(616, 1, 'VOUCHER', '记账凭证编号', 'PZ', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6700, 1, 6000, 'finance_accounts',      '会计科目',   'C', '/finance/accounts',      'view.finance_accounts',      NULL, 'fin:account:query', 'carbon:list',           5, 1, 1, 0, 1),
(6710, 1, 6700, 'finance_account_query',  '查询', 'F', '', '', NULL, 'fin:account:query',  NULL, 1, 0, 0, 0, 1),
(6711, 1, 6700, 'finance_account_create', '新增', 'F', '', '', NULL, 'fin:account:create', NULL, 2, 0, 0, 0, 1),
(6712, 1, 6700, 'finance_account_update', '修改', 'F', '', '', NULL, 'fin:account:update', NULL, 3, 0, 0, 0, 1),
(6713, 1, 6700, 'finance_account_delete', '删除', 'F', '', '', NULL, 'fin:account:delete', NULL, 4, 0, 0, 0, 1),
(6800, 1, 6000, 'finance_voucher',       '记账凭证',   'C', '/finance/vouchers',      'view.finance_voucher',       NULL, 'fin:voucher:query', 'carbon:document-signed', 6, 1, 1, 0, 1),
(6810, 1, 6800, 'finance_voucher_query',  '查询', 'F', '', '', NULL, 'fin:voucher:query',  NULL, 1, 0, 0, 0, 1),
(6811, 1, 6800, 'finance_voucher_create', '新增', 'F', '', '', NULL, 'fin:voucher:create', NULL, 2, 0, 0, 0, 1),
(6812, 1, 6800, 'finance_voucher_update', '修改', 'F', '', '', NULL, 'fin:voucher:update', NULL, 3, 0, 0, 0, 1),
(6813, 1, 6800, 'finance_voucher_delete', '删除', 'F', '', '', NULL, 'fin:voucher:delete', NULL, 4, 0, 0, 0, 1),
(6814, 1, 6800, 'finance_voucher_post',   '过账', 'F', '', '', NULL, 'fin:voucher:post',   NULL, 5, 0, 0, 0, 1),
(6900, 1, 6000, 'finance_trial_balance', '科目余额表', 'C', '/finance/trial-balance', 'view.finance_trial_balance', NULL, 'fin:ledger:query',  'carbon:chart-line',      7, 1, 1, 0, 1),
(6910, 1, 6900, 'finance_trial_balance_query', '查询', 'F', '', '', NULL, 'fin:ledger:query', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6700, 6710, 6711, 6712, 6713,
                 6800, 6810, 6811, 6812, 6813, 6814,
                 6900, 6910);
