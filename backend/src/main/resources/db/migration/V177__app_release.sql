-- In-app update: APK release registry hosted by the backend.
-- The admin uploads an APK, publishes a version, and the Android client checks
-- /api/v1/public/app-version/android and downloads /api/v1/public/app-version/android/download.

CREATE TABLE `sys_app_release` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL DEFAULT 1,
    `platform`       VARCHAR(20)  NOT NULL DEFAULT 'android',
    `version_code`   INT          NOT NULL,
    `version_name`   VARCHAR(50)  NOT NULL,
    `file_name`      VARCHAR(200) NOT NULL,
    `object_key`     VARCHAR(300) NOT NULL,
    `file_size`      BIGINT       NOT NULL DEFAULT 0,
    `md5`            VARCHAR(64)  NULL,
    `notes`          VARCHAR(1000) NULL,
    `force_update`   INT          NOT NULL DEFAULT 0,
    `published`      INT          NOT NULL DEFAULT 0,
    `download_count` INT          NOT NULL DEFAULT 0,
    `created_by`     VARCHAR(100) NULL,
    `created_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)  NULL,
    `version`        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_app_release_platform` (`platform`, `published`, `version_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1180, 1, 1000, 'system_app-version', 'APP 版本管理', 'C', '/system/app-version',
 'view.system_app_version', NULL, 'system:app:query', 'carbon:mobile', 71, 1, 1, 0, 1),
(1181, 1, 1180, 'system_app_version_query', '查询', 'F', '', '', NULL, 'system:app:query', NULL, 1, 0, 0, 0, 1),
(1182, 1, 1180, 'system_app_version_upload', '上传版本', 'F', '', '', NULL, 'system:app:upload', NULL, 2, 0, 0, 0, 1),
(1183, 1, 1180, 'system_app_version_publish', '发布/下线', 'F', '', '', NULL, 'system:app:publish', NULL, 3, 0, 0, 0, 1),
(1184, 1, 1180, 'system_app_version_delete', '删除', 'F', '', '', NULL, 'system:app:delete', NULL, 4, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN')
  AND m.`id` IN (1180, 1181, 1182, 1183, 1184);
