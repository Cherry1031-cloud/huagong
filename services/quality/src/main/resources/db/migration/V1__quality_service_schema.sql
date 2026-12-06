-- Quality service: inspections, COA, MSDS and hazardous chemical credentials.

CREATE TABLE `qc_inspection_lot` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `code`              VARCHAR(50)   NOT NULL,
    `inspection_type`   VARCHAR(20)   NOT NULL,
    `product_id`        BIGINT        NULL,
    `product_name`      VARCHAR(200)  NOT NULL,
    `batch_no`          VARCHAR(50)   NULL,
    `supplier_id`       BIGINT        NULL,
    `purchase_order_id` BIGINT        NULL,
    `quantity`          DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `inspector_id`      BIGINT        NULL,
    `inspected_at`      DATETIME(3)   NULL,
    `conclusion`        VARCHAR(500)  NULL,
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_qc_lot_code` (`tenant_id`, `code`),
    KEY `idx_qc_lot_status` (`tenant_id`, `status`),
    KEY `idx_qc_lot_batch` (`tenant_id`, `batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `qc_inspection_item` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL,
    `lot_id`       BIGINT       NOT NULL,
    `item_name`    VARCHAR(100) NOT NULL,
    `standard`     VARCHAR(200) NULL,
    `result_value` VARCHAR(200) NULL,
    `conclusion`   VARCHAR(10)  NOT NULL,
    `remark`       VARCHAR(500) NULL,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_qc_item_lot` (`tenant_id`, `lot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `qc_coa` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL,
    `lot_id`       BIGINT       NOT NULL,
    `code`         VARCHAR(50)  NOT NULL,
    `product_name` VARCHAR(200) NOT NULL,
    `batch_no`     VARCHAR(50)  NULL,
    `content`      MEDIUMTEXT   NOT NULL,
    `status`       VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    `issued_at`    DATETIME(3)  NULL,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_qc_coa_code` (`tenant_id`, `code`),
    KEY `idx_qc_coa_lot` (`tenant_id`, `lot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `qc_msds` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL,
    `product_id`   BIGINT       NULL,
    `product_name` VARCHAR(200) NOT NULL,
    `version`      VARCHAR(20)  NOT NULL,
    `content`      MEDIUMTEXT   NOT NULL,
    `status`       VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version_no`   INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_qc_msds_product_version` (`tenant_id`, `product_name`, `version`),
    KEY `idx_qc_msds_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `qc_hazard_credential` (
    `id`              BIGINT       NOT NULL,
    `tenant_id`       BIGINT       NOT NULL,
    `holder_name`     VARCHAR(200) NOT NULL,
    `credential_type` VARCHAR(50)  NOT NULL,
    `license_no`      VARCHAR(50)  NOT NULL,
    `valid_from`      DATE         NULL,
    `valid_to`        DATE         NULL,
    `status`          VARCHAR(20)  NOT NULL DEFAULT 'VALID',
    `remark`          VARCHAR(500) NULL,
    `created_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)  NULL,
    `version`         INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_qc_hazard_license` (`tenant_id`, `license_no`),
    KEY `idx_qc_hazard_valid_to` (`tenant_id`, `valid_to`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `quality_outbox` (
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
    KEY `idx_quality_outbox_status` (`status`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
