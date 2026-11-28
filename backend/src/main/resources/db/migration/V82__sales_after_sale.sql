CREATE TABLE `sal_after_sale` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL,
    `company_id`  BIGINT       NULL,
    `ticket_no`   VARCHAR(50)  NOT NULL,
    `customer_id` BIGINT       NULL,
    `contract_id` BIGINT       NULL,
    `type`        VARCHAR(20)  NOT NULL DEFAULT 'REPAIR',
    `status`      VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    `description` VARCHAR(1000) NULL,
    `resolution`  VARCHAR(1000) NULL,
    `owner_id`    BIGINT       NULL,
    `dept_id`     BIGINT       NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_after_sale_no` (`tenant_id`, `ticket_no`),
    KEY `idx_after_sale_company` (`tenant_id`, `company_id`),
    KEY `idx_after_sale_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), t.`id`, 3000, 'sales_after_sale', '售后服务', 'C',
       '/sales/after-sale', 'view.sales_after_sale', NULL,
       'sal:aftersale:query', 'carbon:tools', 9, 1, 1, 0, 1
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL;

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`code` = 'R_SUPER'
WHERE m.`route_name` = 'sales_after_sale';
