-- Tenant-scoped custom fields: definitions plus per-record values.
-- Entity types are free-form (CUSTOMER, LEAD, CONTRACT, ...); the designer
-- page lists them as suggestions.

CREATE TABLE `sys_custom_field_definition` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL DEFAULT 1,
    `entity_type`   VARCHAR(50)  NOT NULL,
    `field_key`     VARCHAR(50)  NOT NULL,
    `label`         VARCHAR(100) NOT NULL,
    `field_type`    VARCHAR(20)  NOT NULL,
    `options_json`  TEXT         NULL,
    `required_flag` TINYINT      NOT NULL DEFAULT 0,
    `sort`          INT          NOT NULL DEFAULT 0,
    `status`        TINYINT      NOT NULL DEFAULT 1,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `version`       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_custom_field_def` (`tenant_id`, `entity_type`, `field_key`),
    KEY `idx_custom_field_entity` (`tenant_id`, `entity_type`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_custom_field_value` (
    `id`          BIGINT      NOT NULL,
    `tenant_id`   BIGINT      NOT NULL DEFAULT 1,
    `entity_type` VARCHAR(50) NOT NULL,
    `entity_id`   VARCHAR(64) NOT NULL,
    `field_key`   VARCHAR(50) NOT NULL,
    `value_text`  TEXT        NULL,
    `updated_at`  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_custom_field_value`
        (`tenant_id`, `entity_type`, `entity_id`, `field_key`),
    KEY `idx_custom_field_value_entity` (`tenant_id`, `entity_type`, `entity_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
