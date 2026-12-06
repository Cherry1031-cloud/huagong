-- Estimated payables (provisional cost) and invoice offsets.

CREATE TABLE `fin_estimated_payable` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `source_type`       VARCHAR(30)   NOT NULL DEFAULT 'PURCHASE_RECEIPT',
    `source_id`         BIGINT        NULL,
    `purchase_order_id` BIGINT        NULL,
    `order_code`        VARCHAR(50)   NULL,
    `supplier_id`       BIGINT        NOT NULL,
    `supplier_name`     VARCHAR(200)  NOT NULL,
    `amount`            DECIMAL(18,4) NOT NULL,
    `offset_amount`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_estimated_source` (`tenant_id`, `source_type`, `source_id`),
    KEY `idx_estimated_supplier` (`tenant_id`, `supplier_id`),
    KEY `idx_estimated_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_estimated_offset` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `estimated_id` BIGINT        NOT NULL,
    `invoice_id`   BIGINT        NOT NULL,
    `amount`       DECIMAL(18,4) NOT NULL,
    `remark`       VARCHAR(500)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_estimated_offset_doc` (`tenant_id`, `estimated_id`),
    KEY `idx_estimated_offset_invoice` (`tenant_id`, `invoice_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
