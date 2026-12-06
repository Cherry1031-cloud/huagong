-- Prepayments, refunds and invoice verification metadata.

CREATE TABLE `fin_prepayment` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL,
    `direction`       VARCHAR(10)   NOT NULL,
    `partner_id`      BIGINT        NOT NULL,
    `partner_name`    VARCHAR(200)  NOT NULL,
    `total_amount`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `used_amount`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `refunded_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`          VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_prepayment_partner` (`tenant_id`, `direction`, `partner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_prepayment_usage` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL,
    `prepayment_id` BIGINT        NOT NULL,
    `biz_type`      VARCHAR(30)   NOT NULL,
    `biz_id`        BIGINT        NULL,
    `amount`        DECIMAL(18,4) NOT NULL,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_prepayment_usage_doc` (`tenant_id`, `prepayment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_refund_request` (
    `id`                   BIGINT        NOT NULL,
    `tenant_id`            BIGINT        NOT NULL,
    `code`                 VARCHAR(50)   NOT NULL,
    `source_type`          VARCHAR(30)   NOT NULL,
    `source_id`            BIGINT        NULL,
    `partner_id`           BIGINT        NOT NULL,
    `partner_name`         VARCHAR(200)  NOT NULL,
    `amount`               DECIMAL(18,4) NOT NULL,
    `reason`               VARCHAR(500)  NOT NULL,
    `status`               VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `approval_instance_id` BIGINT        NULL,
    `remark`               VARCHAR(500)  NULL,
    `created_at`           DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`           DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`           DATETIME(3)   NULL,
    `version`              INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_refund_code` (`tenant_id`, `code`),
    KEY `idx_refund_source` (`tenant_id`, `source_type`, `source_id`),
    KEY `idx_refund_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE `fin_invoice`
    ADD COLUMN `verify_status`  VARCHAR(20)  NOT NULL DEFAULT 'UNVERIFIED' AFTER `status`,
    ADD COLUMN `verify_ref`     VARCHAR(100) NULL AFTER `verify_status`,
    ADD COLUMN `verify_message` VARCHAR(500) NULL AFTER `verify_ref`,
    ADD COLUMN `verified_at`    DATETIME(3)  NULL AFTER `verify_message`;
