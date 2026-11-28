-- Group companies inside one tenant. Finance and stock remain shared, while
-- customers, quotations, contracts and purchase orders can be attributed to a
-- company and filtered through the X-Company-Id request header.

CREATE TABLE `sys_company` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL,
    `code`        VARCHAR(50)  NOT NULL,
    `name`        VARCHAR(100) NOT NULL,
    `sort`        INT          NOT NULL DEFAULT 0,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `is_default`  TINYINT      NOT NULL DEFAULT 0,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_company_tenant_code` (`tenant_id`, `code`),
    KEY `idx_company_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_company`
(`id`, `tenant_id`, `code`, `name`, `sort`, `status`, `is_default`, `created_at`, `updated_at`, `version`)
SELECT UUID_SHORT(), t.`id`, 'default', t.`name`, 0, 1, 1, NOW(3), NOW(3), 0
FROM `sys_tenant` t;

ALTER TABLE `crm_customer` ADD COLUMN `company_id` BIGINT NULL;
ALTER TABLE `sal_contract` ADD COLUMN `company_id` BIGINT NULL;
ALTER TABLE `sal_quotation` ADD COLUMN `company_id` BIGINT NULL;
ALTER TABLE `pur_order` ADD COLUMN `company_id` BIGINT NULL;

UPDATE `crm_customer` c
JOIN `sys_company` sc ON sc.`tenant_id` = c.`tenant_id` AND sc.`is_default` = 1
SET c.`company_id` = sc.`id`;

UPDATE `sal_contract` c
JOIN `sys_company` sc ON sc.`tenant_id` = c.`tenant_id` AND sc.`is_default` = 1
SET c.`company_id` = sc.`id`;

UPDATE `sal_quotation` c
JOIN `sys_company` sc ON sc.`tenant_id` = c.`tenant_id` AND sc.`is_default` = 1
SET c.`company_id` = sc.`id`;

UPDATE `pur_order` c
JOIN `sys_company` sc ON sc.`tenant_id` = c.`tenant_id` AND sc.`is_default` = 1
SET c.`company_id` = sc.`id`;

CREATE INDEX `idx_customer_company` ON `crm_customer` (`tenant_id`, `company_id`);
CREATE INDEX `idx_contract_company` ON `sal_contract` (`tenant_id`, `company_id`);
CREATE INDEX `idx_quotation_company` ON `sal_quotation` (`tenant_id`, `company_id`);
CREATE INDEX `idx_pur_order_company` ON `pur_order` (`tenant_id`, `company_id`);
