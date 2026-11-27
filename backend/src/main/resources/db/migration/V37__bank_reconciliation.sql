-- M15-02c bank accounts and bank reconciliation.

CREATE TABLE `fin_bank_account` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `name`            VARCHAR(100)  NOT NULL,
    `account_no`      VARCHAR(50)   NOT NULL,
    `bank_name`       VARCHAR(100)  NULL,
    `gl_account_code` VARCHAR(20)   NOT NULL DEFAULT '1002',
    `currency`        VARCHAR(10)   NOT NULL DEFAULT 'CNY',
    `opening_balance` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`          INT           NOT NULL DEFAULT 1,
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_bank_account_tenant_no` (`tenant_id`, `account_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_bank_statement` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `bank_account_id` BIGINT        NOT NULL,
    `transaction_date` DATE         NOT NULL,
    `direction`       VARCHAR(10)   NOT NULL,
    `amount`          DECIMAL(18,4) NOT NULL DEFAULT 0,
    `counterparty`    VARCHAR(200)  NULL,
    `summary`         VARCHAR(255)  NULL,
    `status`          VARCHAR(20)   NOT NULL DEFAULT 'UNMATCHED',
    `matched_type`    VARCHAR(20)   NULL,
    `matched_id`      BIGINT        NULL,
    `matched_no`      VARCHAR(50)   NULL,
    `matched_at`      DATETIME(3)   NULL,
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_bank_statement_account` (`tenant_id`, `bank_account_id`, `transaction_date`),
    KEY `idx_bank_statement_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6950, 1, 6000, 'finance_bank_accounts', '银行账户', 'C', '/finance/bank-accounts', 'view.finance_bank_accounts', NULL, 'fin:bank:query', 'carbon:bank', 8, 1, 1, 0, 1),
(6951, 1, 6950, 'finance_bank_account_query',  '查询', 'F', '', '', NULL, 'fin:bank:query',  NULL, 1, 0, 0, 0, 1),
(6952, 1, 6950, 'finance_bank_account_create', '新增', 'F', '', '', NULL, 'fin:bank:create', NULL, 2, 0, 0, 0, 1),
(6953, 1, 6950, 'finance_bank_account_update', '修改', 'F', '', '', NULL, 'fin:bank:update', NULL, 3, 0, 0, 0, 1),
(6954, 1, 6950, 'finance_bank_account_delete', '删除', 'F', '', '', NULL, 'fin:bank:delete', NULL, 4, 0, 0, 0, 1),
(6960, 1, 6000, 'finance_bank_recon', '银行对账', 'C', '/finance/bank-recon', 'view.finance_bank_recon', NULL, 'fin:recon:query', 'carbon:compare', 9, 1, 1, 0, 1),
(6961, 1, 6960, 'finance_bank_recon_query',  '查询',   'F', '', '', NULL, 'fin:recon:query',   NULL, 1, 0, 0, 0, 1),
(6962, 1, 6960, 'finance_bank_recon_create', '新增流水', 'F', '', '', NULL, 'fin:recon:create',  NULL, 2, 0, 0, 0, 1),
(6963, 1, 6960, 'finance_bank_recon_match',  '匹配',   'F', '', '', NULL, 'fin:recon:match',   NULL, 3, 0, 0, 0, 1),
(6964, 1, 6960, 'finance_bank_recon_unmatch', '取消匹配', 'F', '', '', NULL, 'fin:recon:unmatch', NULL, 4, 0, 0, 0, 1),
(6965, 1, 6960, 'finance_bank_recon_delete', '删除',   'F', '', '', NULL, 'fin:recon:delete',  NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6950, 6951, 6952, 6953, 6954,
                 6960, 6961, 6962, 6963, 6964, 6965);
