-- User-defined reports over whitelisted data sources.

CREATE TABLE `sys_custom_report` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL DEFAULT 1,
    `name`         VARCHAR(100) NOT NULL,
    `source_key`   VARCHAR(50)  NOT NULL,
    `fields_json`  TEXT         NOT NULL,
    `filters_json` TEXT         NULL,
    `owner_id`     BIGINT       NOT NULL,
    `shared`       TINYINT      NOT NULL DEFAULT 0,
    `status`       TINYINT      NOT NULL DEFAULT 1,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_custom_report_owner` (`tenant_id`, `owner_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1151, 1, 1000, 'system_custom_reports', '自定义报表', 'C', '/system/reports/custom',
 'view.report_custom', NULL, 'report:query', 'carbon:data-table', 11, 1, 0, 0, 1),
(1261, 1, 1151, 'report_design_manage', '设计报表', 'F', '', '', NULL,
 'report:design:manage', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2) AND m.`id` IN (1151, 1261);
