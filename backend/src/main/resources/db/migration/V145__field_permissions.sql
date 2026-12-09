-- Configurable field-level permissions: HIDE/MASK per business type, role or user.

CREATE TABLE IF NOT EXISTS `sys_field_permission` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL DEFAULT 1,
    `biz_type`   VARCHAR(50)  NOT NULL,
    `field_key`  VARCHAR(64)  NOT NULL,
    `role_id`    BIGINT       NULL,
    `user_id`    BIGINT       NULL,
    `mode`       VARCHAR(10)  NOT NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_field_permission_role` (`tenant_id`, `biz_type`, `field_key`, `role_id`),
    UNIQUE KEY `uk_field_permission_user` (`tenant_id`, `biz_type`, `field_key`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1163, 1, 1000, 'system_field_permission', '字段权限', 'F', '', '', NULL,
 'system:field:permission', NULL, 65, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1163 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN');
