-- Lead follow-up history + contract status permission split (sales submit, boss approve).

CREATE TABLE `crm_lead_follow` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `lead_id`          BIGINT        NOT NULL,
    `content`          VARCHAR(2000) NOT NULL,
    `next_follow_time` DATETIME      NULL,
    `owner_id`         BIGINT        NULL,
    `dept_id`          BIGINT        NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_lead_follow_lead` (`tenant_id`, `lead_id`, `created_at`),
    KEY `idx_lead_follow_owner` (`tenant_id`, `owner_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='线索跟进记录';

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'sales_contract_approve', '生效/完成/关闭', 'F', '', '', NULL,
       'sal:contract:approve', NULL, 6, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'sales_contract' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x
                  WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'sales_contract_approve');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` = 'sales_contract_approve'
  AND r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP');
