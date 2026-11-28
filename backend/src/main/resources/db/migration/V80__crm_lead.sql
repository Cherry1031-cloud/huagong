CREATE TABLE `crm_lead` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL,
    `company_id`    BIGINT       NULL,
    `name`          VARCHAR(200) NOT NULL,
    `contact`       VARCHAR(100) NULL,
    `phone`         VARCHAR(32)  NULL,
    `email`         VARCHAR(128) NULL,
    `source`        VARCHAR(50)  NULL,
    `status`        VARCHAR(20)  NOT NULL DEFAULT 'NEW',
    `owner_id`      BIGINT       NULL,
    `dept_id`       BIGINT       NULL,
    `next_follow_time` DATETIME  NULL,
    `converted_customer_id` BIGINT NULL,
    `remark`        VARCHAR(500) NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)  NULL,
    `version`       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_lead_company` (`tenant_id`, `company_id`),
    KEY `idx_lead_owner` (`tenant_id`, `owner_id`),
    KEY `idx_lead_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), t.`id`, 2000, 'crm_lead', '线索管理', 'C',
       '/crm/lead', 'view.crm_lead', NULL,
       'crm:lead:query', 'carbon:user-follow', 1, 1, 1, 0, 1
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL;

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`code` = 'R_SUPER'
WHERE m.`route_name` = 'crm_lead';
