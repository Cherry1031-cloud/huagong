-- M15-02g sales receipt records for ledger posting.

CREATE TABLE `sal_receipt_record` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `plan_id`      BIGINT        NOT NULL,
    `contract_id`  BIGINT        NULL,
    `customer_id`  BIGINT        NULL,
    `amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `receive_date` DATE          NULL,
    `remark`       VARCHAR(500)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_receipt_plan` (`tenant_id`, `plan_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
