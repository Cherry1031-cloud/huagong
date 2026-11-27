-- M15-02f financial opening balances.

CREATE TABLE `fin_opening_balance` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `fiscal_year`  INT           NOT NULL,
    `account_id`   BIGINT        NOT NULL,
    `debit_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `credit_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_opening_year_account` (`tenant_id`, `fiscal_year`, `account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6995, 1, 6000, 'finance_opening_balances', '期初余额', 'C', '/finance/opening-balances', 'view.finance_opening_balances', NULL, 'fin:opening:query', 'carbon:document-add', 13, 1, 1, 0, 1),
(6996, 1, 6995, 'finance_opening_save', '保存', 'F', '', '', NULL, 'fin:opening:save', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6995, 6996);
