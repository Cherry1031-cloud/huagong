-- M15-02d currencies and base-currency amounts for contracts/invoices.

CREATE TABLE `fin_currency` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `code`         VARCHAR(10)   NOT NULL,
    `name`         VARCHAR(50)   NOT NULL,
    `symbol`       VARCHAR(10)   NULL,
    `rate_to_base` DECIMAL(18,6) NOT NULL DEFAULT 1,
    `status`       INT           NOT NULL DEFAULT 1,
    `remark`       VARCHAR(500)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_currency_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `fin_currency`
(`id`, `tenant_id`, `code`, `name`, `symbol`, `rate_to_base`, `status`, `remark`) VALUES
(6001, 1, 'CNY', '人民币', '¥', 1.000000, 1, '本位币'),
(6002, 1, 'USD', '美元', '$', 7.200000, 1, '参考汇率'),
(6003, 1, 'EUR', '欧元', '€', 7.800000, 1, '参考汇率'),
(6004, 1, 'HKD', '港币', 'HK$', 0.920000, 1, '参考汇率');

ALTER TABLE `sal_contract`
    ADD COLUMN `exchange_rate`     DECIMAL(18,6) NOT NULL DEFAULT 1 AFTER `currency`,
    ADD COLUMN `base_total_amount` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `total_amount`,
    ADD COLUMN `base_gross_profit` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `gross_profit`;

UPDATE `sal_contract`
SET `base_total_amount` = `total_amount`,
    `base_gross_profit` = `gross_profit`;

ALTER TABLE `fin_invoice`
    ADD COLUMN `currency`           VARCHAR(10)   NOT NULL DEFAULT 'CNY' AFTER `invoice_type`,
    ADD COLUMN `exchange_rate`      DECIMAL(18,6) NOT NULL DEFAULT 1 AFTER `currency`,
    ADD COLUMN `base_amount_excl_tax` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `total_amount`,
    ADD COLUMN `base_tax_amount`    DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `base_amount_excl_tax`,
    ADD COLUMN `base_total_amount`  DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `base_tax_amount`;

UPDATE `fin_invoice`
SET `base_amount_excl_tax` = `amount_excl_tax`,
    `base_tax_amount` = `tax_amount`,
    `base_total_amount` = `total_amount`;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6970, 1, 6000, 'finance_currencies', '币种管理', 'C', '/finance/currencies', 'view.finance_currencies', NULL, 'fin:currency:query', 'carbon:currency', 10, 1, 1, 0, 1),
(6971, 1, 6970, 'finance_currency_query',  '查询', 'F', '', '', NULL, 'fin:currency:query',  NULL, 1, 0, 0, 0, 1),
(6972, 1, 6970, 'finance_currency_create', '新增', 'F', '', '', NULL, 'fin:currency:create', NULL, 2, 0, 0, 0, 1),
(6973, 1, 6970, 'finance_currency_update', '修改', 'F', '', '', NULL, 'fin:currency:update', NULL, 3, 0, 0, 0, 1),
(6974, 1, 6970, 'finance_currency_delete', '删除', 'F', '', '', NULL, 'fin:currency:delete', NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6970, 6971, 6972, 6973, 6974);
