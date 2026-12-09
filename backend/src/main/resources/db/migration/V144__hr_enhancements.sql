-- HR: salary adjustment history and org-structure versions.

CREATE TABLE IF NOT EXISTS `hr_salary_adjustment` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `user_id`        BIGINT        NOT NULL,
    `before_base`    DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    `after_base`     DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    `before_social`  DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    `after_social`   DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    `before_fund`    DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    `after_fund`     DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    `effective_date` DATE          NULL,
    `reason`         VARCHAR(500)  NULL,
    `operator_id`    BIGINT        NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_salary_adjustment_user` (`tenant_id`, `user_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `sys_org_version` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `version_no`  INT          NOT NULL,
    `name`        VARCHAR(100) NOT NULL,
    `snapshot`    MEDIUMTEXT   NOT NULL,
    `operator_id` BIGINT       NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_org_version` (`tenant_id`, `version_no`),
    KEY `idx_org_version_time` (`tenant_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1162, 1, 1000, 'system_org_versions', '组织架构版本', 'F', '', '', NULL,
 'system:org:version', NULL, 64, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1162 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN');
