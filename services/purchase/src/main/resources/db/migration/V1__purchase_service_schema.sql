-- Purchase-owned tables for tenant_<id>_purchase.

CREATE TABLE `pur_supplier` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL,
    `code`       VARCHAR(50)  NOT NULL,
    `name`       VARCHAR(200) NOT NULL,
    `contact`    VARCHAR(50)  NULL,
    `phone`      VARCHAR(50)  NULL,
    `email`      VARCHAR(100) NULL,
    `address`    VARCHAR(500) NULL,
    `status`     INT          NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_supplier_tenant_code` (`tenant_id`, `code`),
    KEY `idx_supplier_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pur_order` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL,
    `company_id`     BIGINT        NULL,
    `code`           VARCHAR(50)   NOT NULL,
    `supplier_id`    BIGINT        NOT NULL,
    `order_date`     DATE          NULL,
    `expected_date`  DATE          NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `stock_in_id`    BIGINT        NULL,
    `stock_in_code`  VARCHAR(50)   NULL,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_purchase_order_tenant_code` (`tenant_id`, `code`),
    KEY `idx_purchase_order_supplier` (`tenant_id`, `supplier_id`),
    KEY `idx_purchase_order_company` (`tenant_id`, `company_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pur_order_item` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `order_id`          BIGINT        NOT NULL,
    `product_id`        BIGINT        NOT NULL,
    `product_name`      VARCHAR(200)  NOT NULL,
    `unit`              VARCHAR(20)   NULL,
    `quantity`          DECIMAL(18,4) NOT NULL DEFAULT 0,
    `received_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`            DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`            VARCHAR(255)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_purchase_order_item_doc` (`tenant_id`, `order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pur_return` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `code`              VARCHAR(50)   NOT NULL,
    `supplier_id`       BIGINT        NOT NULL,
    `purchase_order_id` BIGINT        NULL,
    `warehouse_id`      BIGINT        NOT NULL,
    `return_date`       DATE          NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_return_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pur_return_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `return_id`    BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `product_name` VARCHAR(200)  NOT NULL,
    `unit`         VARCHAR(20)   NULL,
    `quantity`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_return_item_doc` (`tenant_id`, `return_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `purchase_outbox` (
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
    KEY `idx_purchase_outbox_status` (`status`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
