-- Allocate sales receipts to invoices (base currency).

CREATE TABLE `fin_invoice_receipt` (
    `id`         BIGINT        NOT NULL,
    `tenant_id`  BIGINT        NOT NULL,
    `invoice_id` BIGINT        NOT NULL,
    `receipt_id` BIGINT        NOT NULL,
    `base_amount` DECIMAL(18,4) NOT NULL,
    `created_at` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted_at` DATETIME      NULL,
    `version`    INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_invoice_receipt` (`tenant_id`, `invoice_id`, `receipt_id`),
    KEY `idx_match_receipt` (`tenant_id`, `receipt_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='发票收款核销';
