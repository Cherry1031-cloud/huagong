-- Tenant-scoped print templates. Content is HTML with {{placeholder}}
-- substitution; rendering escapes every substituted value.

CREATE TABLE `sys_print_template` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL DEFAULT 1,
    `biz_type`   VARCHAR(50)  NOT NULL,
    `code`       VARCHAR(50)  NOT NULL,
    `name`       VARCHAR(100) NOT NULL,
    `content`    MEDIUMTEXT   NOT NULL,
    `status`     TINYINT      NOT NULL DEFAULT 1,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_print_template` (`tenant_id`, `biz_type`, `code`),
    KEY `idx_print_template_tenant` (`tenant_id`, `biz_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
