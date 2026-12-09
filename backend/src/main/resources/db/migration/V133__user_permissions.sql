-- Per-user permission overrides on top of role menus. DENY wins over GRANT and
-- over role-derived permissions. Used for temporary grants/reclaims without
-- changing the user's roles.

CREATE TABLE IF NOT EXISTS `sys_user_permission` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL DEFAULT 1,
    `user_id`    BIGINT       NOT NULL,
    `permission` VARCHAR(100) NOT NULL,
    `effect`     VARCHAR(10)  NOT NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_permission` (`tenant_id`, `user_id`, `permission`),
    KEY `idx_user_permission_user` (`tenant_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1160, 1, 1000, 'system_user_permission', '用户单独授权', 'F', '', '', NULL,
 'system:user:permission', NULL, 62, 0, 0, 0, 1),
(2213, 1, 2100, 'crm_contact_sensitive', '联系人敏感信息', 'F', '', '', NULL,
 'crm:contact:sensitive', NULL, 7, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1160 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 2213 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_SALES_MANAGER');
