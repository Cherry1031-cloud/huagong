-- M17-02b-3 generic bank direct connection.

ALTER TABLE `fin_bank_statement`
    ADD COLUMN `external_id` VARCHAR(100) NULL AFTER `summary`,
    ADD UNIQUE KEY `uk_bank_stmt_external` (`tenant_id`, `bank_account_id`, `external_id`);

CREATE TABLE `fin_bank_channel` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `name`            VARCHAR(100)  NOT NULL,
    `bank_account_id` BIGINT        NOT NULL,
    `provider`        VARCHAR(50)   NOT NULL DEFAULT 'GENERIC',
    `api_url`         VARCHAR(500)  NOT NULL,
    `app_key`         VARCHAR(100)  NULL,
    `app_secret`      VARCHAR(200)  NULL,
    `enabled`         INT           NOT NULL DEFAULT 1,
    `last_sync_at`    DATETIME(3)   NULL,
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_bank_channel_account` (`tenant_id`, `bank_account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6997, 1, 6000, 'finance_bank_channels', '银企直连', 'C', '/finance/bank-channels', 'view.finance_bank_channels', NULL, 'fin:channel:query', 'carbon:connect', 14, 1, 1, 0, 1),
(6984, 1, 6997, 'finance_bank_channel_query', '查询', 'F', '', '', NULL, 'fin:channel:query', NULL, 1, 0, 0, 0, 1),
(6985, 1, 6997, 'finance_bank_channel_save',  '保存', 'F', '', '', NULL, 'fin:channel:save',  NULL, 2, 0, 0, 0, 1),
(6986, 1, 6997, 'finance_bank_channel_sync',  '同步', 'F', '', '', NULL, 'fin:channel:sync',  NULL, 3, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6997, 6984, 6985, 6986);
