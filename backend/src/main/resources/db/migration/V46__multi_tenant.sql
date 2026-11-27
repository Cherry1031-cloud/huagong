-- M18-02 multi-tenant registry and platform tenant management.

CREATE TABLE `sys_tenant` (
    `id`         BIGINT       NOT NULL,
    `code`       VARCHAR(50)  NOT NULL,
    `name`       VARCHAR(100) NOT NULL,
    `status`     INT          NOT NULL DEFAULT 1,
    `expire_at`  DATE         NULL,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tenant_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_tenant` (`id`, `code`, `name`, `status`, `remark`) VALUES
(1, 'default', '默认租户', 1, '系统初始化租户');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(1108, 1, 1000, 'system_tenant', '租户管理', 'C', '/system/tenant', 'view.system_tenant', NULL, 'system:tenant:query', 'carbon:enterprise', 9, 1, 1, 0, 1),
(1126, 1, 1108, 'system_tenant_query',  '查询', 'F', '', '', NULL, 'system:tenant:query',  NULL, 1, 0, 0, 0, 1),
(1127, 1, 1108, 'system_tenant_create', '新增', 'F', '', '', NULL, 'system:tenant:create', NULL, 2, 0, 0, 0, 1),
(1128, 1, 1108, 'system_tenant_update', '修改', 'F', '', '', NULL, 'system:tenant:update', NULL, 3, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, 1, m.`id`
FROM `sys_menu` m
WHERE m.`id` IN (1108, 1126, 1127, 1128);
