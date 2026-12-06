-- Manufacturing service: BOMs, work orders and material issues.

CREATE TABLE `mfg_bom` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL,
    `code`          VARCHAR(50)   NOT NULL,
    `product_id`    BIGINT        NULL,
    `product_name`  VARCHAR(200)  NOT NULL,
    `version`       VARCHAR(20)   NOT NULL,
    `status`        VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `row_version`   INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mfg_bom_code` (`tenant_id`, `code`),
    KEY `idx_mfg_bom_product` (`tenant_id`, `product_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `mfg_bom_item` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL,
    `bom_id`         BIGINT        NOT NULL,
    `component_id`   BIGINT        NULL,
    `component_name` VARCHAR(200)  NOT NULL,
    `quantity`       DECIMAL(18,4) NOT NULL,
    `loss_rate`      DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_bom_item_bom` (`tenant_id`, `bom_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `mfg_work_order` (
    `id`                 BIGINT        NOT NULL,
    `tenant_id`          BIGINT        NOT NULL,
    `code`               VARCHAR(50)   NOT NULL,
    `bom_id`             BIGINT        NOT NULL,
    `product_id`         BIGINT        NULL,
    `product_name`       VARCHAR(200)  NOT NULL,
    `planned_quantity`   DECIMAL(18,4) NOT NULL,
    `completed_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`             VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `planned_start`      DATE          NULL,
    `planned_end`        DATE          NULL,
    `remark`             VARCHAR(500)  NULL,
    `created_at`         DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`         DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`         DATETIME(3)   NULL,
    `row_version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mfg_wo_code` (`tenant_id`, `code`),
    KEY `idx_mfg_wo_status` (`tenant_id`, `status`),
    KEY `idx_mfg_wo_product` (`tenant_id`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `mfg_work_order_material` (
    `id`                 BIGINT        NOT NULL,
    `tenant_id`          BIGINT        NOT NULL,
    `work_order_id`      BIGINT        NOT NULL,
    `component_id`       BIGINT        NULL,
    `component_name`     VARCHAR(200)  NOT NULL,
    `required_quantity`  DECIMAL(18,4) NOT NULL,
    `issued_quantity`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`         DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_wo_material_wo` (`tenant_id`, `work_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `mfg_material_issue` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL,
    `work_order_id` BIGINT        NOT NULL,
    `component_id`  BIGINT        NULL,
    `quantity`      DECIMAL(18,4) NOT NULL,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_issue_wo` (`tenant_id`, `work_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `manufacturing_outbox` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL,
    `isolation_mode` VARCHAR(20)  NOT NULL,
    `aggregate_type` VARCHAR(64)  NOT NULL,
    `aggregate_id`   VARCHAR(64)  NOT NULL,
    `event_type`     VARCHAR(100) NOT NULL,
    `payload`        TEXT         NOT NULL,
    `status`         VARCHAR(20)  NOT NULL,
    `attempts`       INT          NOT NULL DEFAULT 0,
    `last_error`     VARCHAR(1000) NULL,
    `created_at`     TIMESTAMP    NOT NULL,
    `published_at`   TIMESTAMP    NULL,
    PRIMARY KEY (`id`),
    KEY `idx_manufacturing_outbox_status` (`status`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
