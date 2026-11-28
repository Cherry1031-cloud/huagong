CREATE TABLE `inv_location` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL,
    `warehouse_id` BIGINT       NOT NULL,
    `code`         VARCHAR(50)  NOT NULL,
    `name`         VARCHAR(100) NOT NULL,
    `status`       TINYINT      NOT NULL DEFAULT 1,
    `remark`       VARCHAR(500) NULL,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_location_code` (`tenant_id`, `warehouse_id`, `code`),
    KEY `idx_location_warehouse` (`tenant_id`, `warehouse_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), t.`id`, 4000, 'inventory_location', '库位管理', 'C',
       '/inventory/location', 'view.inventory_location', NULL,
       'inv:location:query', 'carbon:location', 9, 1, 1, 0, 1
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL;

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`code` = 'R_SUPER'
WHERE m.`route_name` = 'inventory_location';
