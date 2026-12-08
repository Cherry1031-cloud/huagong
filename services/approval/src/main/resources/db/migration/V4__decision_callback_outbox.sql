-- Durable outbox for final-decision callbacks to the monolith. A committed
-- approval decision survives callback outages; the retry job delivers with
-- exponential backoff. At-least-once: the receiver must treat duplicates as
-- idempotent.

CREATE TABLE `appr_decision_callback` (
    `id`              BIGINT       NOT NULL,
    `tenant_id`       BIGINT       NOT NULL,
    `instance_id`     BIGINT       NOT NULL,
    `biz_type`        VARCHAR(50)  NOT NULL,
    `biz_id`          BIGINT       NULL,
    `biz_no`          VARCHAR(64)  NULL,
    `approved`        TINYINT      NOT NULL,
    `comment`         VARCHAR(500) NULL,
    `payload`         MEDIUMTEXT   NULL,
    `status`          VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, SENT, FAILED',
    `attempts`        INT          NOT NULL DEFAULT 0,
    `next_attempt_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `last_error`      VARCHAR(500) NULL,
    `created_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_callback_instance` (`tenant_id`, `instance_id`),
    KEY `idx_callback_retry` (`status`, `next_attempt_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
