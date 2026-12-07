-- Permission templates: reusable permission bundles applied to roles.

CREATE TABLE `sys_permission_template` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL,
    `code`       VARCHAR(50)  NOT NULL,
    `name`       VARCHAR(100) NOT NULL,
    `scope_type` VARCHAR(20)  NOT NULL DEFAULT 'ROLE',
    `status`     TINYINT      NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_permission_template_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_permission_template_item` (
    `id`        BIGINT       NOT NULL,
    `tenant_id` BIGINT       NOT NULL,
    `template_id` BIGINT     NOT NULL,
    `item_type` VARCHAR(20)  NOT NULL,
    `item_value` VARCHAR(100) NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_permission_template_item` (`tenant_id`, `template_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_role_template` (
    `tenant_id`   BIGINT NOT NULL,
    `role_id`     BIGINT NOT NULL,
    `template_id` BIGINT NOT NULL,
    `applied_at`  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`tenant_id`, `role_id`),
    KEY `idx_role_template_template` (`tenant_id`, `template_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
