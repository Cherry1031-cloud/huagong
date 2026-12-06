-- Finance-owned core tables for tenant_<id>_finance.

CREATE TABLE `fin_account` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL,
    `code`       VARCHAR(20)  NOT NULL,
    `name`       VARCHAR(100) NOT NULL,
    `category`   VARCHAR(20)  NOT NULL,
    `direction`  VARCHAR(10)  NOT NULL,
    `parent_id`  BIGINT       NULL,
    `level`      INT          NOT NULL DEFAULT 1,
    `status`     INT          NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_account_tenant_code` (`tenant_id`, `code`),
    KEY `idx_account_category` (`tenant_id`, `category`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_receivable` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL,
    `source_type`     VARCHAR(30)   NOT NULL DEFAULT 'MANUAL',
    `source_id`       BIGINT        NULL,
    `source_no`       VARCHAR(50)   NULL,
    `customer_id`     BIGINT        NOT NULL,
    `total_amount`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `received_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `due_date`        DATE          NULL,
    `status`          VARCHAR(20)   NOT NULL DEFAULT 'UNPAID',
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_receivable_customer` (`tenant_id`, `customer_id`),
    KEY `idx_receivable_due` (`tenant_id`, `due_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_receipt_record` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL,
    `receivable_id` BIGINT        NOT NULL,
    `amount`        DECIMAL(18,4) NOT NULL,
    `receipt_date`  DATE          NULL,
    `method`        VARCHAR(20)   NULL,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_receipt_receivable` (`tenant_id`, `receivable_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_payable` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `purchase_order_id` BIGINT        NOT NULL,
    `order_code`        VARCHAR(50)   NOT NULL,
    `supplier_id`       BIGINT        NOT NULL,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `paid_amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `due_date`          DATE          NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'UNPAID',
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payable_order` (`tenant_id`, `purchase_order_id`),
    KEY `idx_payable_supplier` (`tenant_id`, `supplier_id`),
    KEY `idx_payable_due` (`tenant_id`, `due_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_payment_record` (
    `id`         BIGINT        NOT NULL,
    `tenant_id`  BIGINT        NOT NULL,
    `payable_id` BIGINT        NOT NULL,
    `amount`     DECIMAL(18,4) NOT NULL,
    `pay_date`   DATE          NULL,
    `method`     VARCHAR(20)   NULL,
    `remark`     VARCHAR(500)  NULL,
    `created_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)   NULL,
    `version`    INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_payment_payable` (`tenant_id`, `payable_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_invoice` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `direction`         VARCHAR(10)   NOT NULL,
    `invoice_type`      VARCHAR(20)   NOT NULL DEFAULT 'NORMAL',
    `invoice_code`      VARCHAR(50)   NULL,
    `invoice_no`        VARCHAR(50)   NOT NULL,
    `partner_id`        BIGINT        NOT NULL,
    `partner_name`      VARCHAR(200)  NOT NULL,
    `invoice_date`      DATE          NULL,
    `amount_excl_tax`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `tax_rate`          DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `tax_amount`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `contract_id`       BIGINT        NULL,
    `purchase_order_id` BIGINT        NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'NORMAL',
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_invoice_direction` (`tenant_id`, `direction`, `invoice_no`),
    KEY `idx_invoice_partner` (`tenant_id`, `partner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_expense` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `code`         VARCHAR(50)   NOT NULL,
    `applicant_id` BIGINT        NOT NULL,
    `dept_id`      BIGINT        NULL,
    `title`        VARCHAR(200)  NOT NULL,
    `expense_date` DATE          NULL,
    `total_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`       VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `payee`        VARCHAR(100)  NULL,
    `remark`       VARCHAR(500)  NULL,
    `submitted_at` DATETIME(3)   NULL,
    `approved_at`  DATETIME(3)   NULL,
    `paid_at`      DATETIME(3)   NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_expense_tenant_code` (`tenant_id`, `code`),
    KEY `idx_expense_applicant` (`tenant_id`, `applicant_id`),
    KEY `idx_expense_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_expense_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `expense_id`   BIGINT        NOT NULL,
    `expense_date` DATE          NULL,
    `category`     VARCHAR(50)   NULL,
    `amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_expense_item_doc` (`tenant_id`, `expense_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_voucher` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `code`         VARCHAR(50)   NOT NULL,
    `voucher_date` DATE          NOT NULL,
    `period`       VARCHAR(7)    NOT NULL,
    `status`       VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `source_type`  VARCHAR(50)   NULL,
    `source_id`    BIGINT        NULL,
    `source_no`    VARCHAR(50)   NULL,
    `total_debit`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_credit` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(500)  NULL,
    `posted_at`    DATETIME(3)   NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_voucher_tenant_code` (`tenant_id`, `code`),
    KEY `idx_voucher_period` (`tenant_id`, `period`),
    KEY `idx_voucher_source` (`tenant_id`, `source_type`, `source_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_voucher_entry` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `voucher_id`   BIGINT        NOT NULL,
    `line_no`      INT           NOT NULL DEFAULT 1,
    `account_id`   BIGINT        NOT NULL,
    `account_code` VARCHAR(20)   NOT NULL,
    `account_name` VARCHAR(100)  NOT NULL,
    `summary`      VARCHAR(255)  NULL,
    `debit`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `credit`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_voucher_entry_doc` (`tenant_id`, `voucher_id`),
    KEY `idx_voucher_entry_account` (`tenant_id`, `account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_period` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL,
    `period`     VARCHAR(7)   NOT NULL,
    `status`     VARCHAR(10)  NOT NULL DEFAULT 'OPEN',
    `closed_at`  DATETIME(3)  NULL,
    `closed_by`  BIGINT       NULL,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_period_tenant` (`tenant_id`, `period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `finance_outbox` (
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
    KEY `idx_finance_outbox_status` (`status`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
