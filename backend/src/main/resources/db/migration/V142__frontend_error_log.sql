-- In-app frontend error reports (no third-party service).

CREATE TABLE IF NOT EXISTS `sys_frontend_error` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `user_id`     BIGINT       NULL,
    `username`    VARCHAR(100) NULL,
    `message`     VARCHAR(1000) NOT NULL,
    `stack`       TEXT         NULL,
    `page_url`    VARCHAR(500) NULL,
    `user_agent`  VARCHAR(500) NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_frontend_error_time` (`tenant_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1161, 1, 1000, 'system_frontend_errors', '前端错误', 'F', '', '', NULL,
 'system:error:query', NULL, 63, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1161 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN');
