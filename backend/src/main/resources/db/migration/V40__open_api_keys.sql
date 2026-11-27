-- M18-01 open platform API keys and read-only open APIs.

CREATE TABLE `sys_api_key` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `name`          VARCHAR(100)  NOT NULL,
    `access_key`    VARCHAR(50)   NOT NULL,
    `secret_hash`   VARCHAR(100)  NOT NULL,
    `scopes`        VARCHAR(500)  NOT NULL,
    `status`        INT           NOT NULL DEFAULT 1,
    `last_used_at`  DATETIME(3)   NULL,
    `request_count` BIGINT        NOT NULL DEFAULT 0,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_api_key_access` (`tenant_id`, `access_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(1107, 1, 1000, 'system_open_api', '开放平台', 'C', '/system/open-api', 'view.system_open_api', NULL, 'system:openapi:query', 'carbon:api', 8, 1, 1, 0, 1),
(1121, 1, 1107, 'system_open_api_query',  '查询',   'F', '', '', NULL, 'system:openapi:query',  NULL, 1, 0, 0, 0, 1),
(1122, 1, 1107, 'system_open_api_create', '新增',   'F', '', '', NULL, 'system:openapi:create', NULL, 2, 0, 0, 0, 1),
(1123, 1, 1107, 'system_open_api_update', '修改',   'F', '', '', NULL, 'system:openapi:update', NULL, 3, 0, 0, 0, 1),
(1124, 1, 1107, 'system_open_api_delete', '删除',   'F', '', '', NULL, 'system:openapi:delete', NULL, 4, 0, 0, 0, 1),
(1125, 1, 1107, 'system_open_api_rotate', '重置密钥', 'F', '', '', NULL, 'system:openapi:rotate', NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2)
  AND m.`id` IN (1107, 1121, 1122, 1123, 1124, 1125);
