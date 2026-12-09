-- Quotation approval and contract change trail.

CREATE TABLE IF NOT EXISTS `sal_contract_change` (
    `id`           BIGINT      NOT NULL,
    `tenant_id`    BIGINT      NOT NULL DEFAULT 1,
    `contract_id`  BIGINT      NOT NULL,
    `change_type`  VARCHAR(30) NOT NULL,
    `source_type`  VARCHAR(30) NULL,
    `source_id`    BIGINT      NULL,
    `summary`      VARCHAR(500) NULL,
    `before_json`  TEXT        NULL,
    `after_json`   TEXT        NULL,
    `operator_id`  BIGINT      NULL,
    `created_at`   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_contract_change` (`tenant_id`, `contract_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
