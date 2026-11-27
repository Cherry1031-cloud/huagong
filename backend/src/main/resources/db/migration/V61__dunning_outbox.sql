-- Dunning outbox with retries and delivery receipts.

CREATE TABLE `sys_dunning_message` (
    `id`                  BIGINT       NOT NULL,
    `tenant_id`           BIGINT       NOT NULL,
    `bill_id`             BIGINT       NOT NULL,
    `channel`             VARCHAR(20)  NOT NULL,
    `recipient`           VARCHAR(255) NOT NULL,
    `subject`             VARCHAR(255) NULL,
    `content`             TEXT         NOT NULL,
    `status`              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    `attempts`            INT          NOT NULL DEFAULT 0,
    `next_attempt_at`     DATETIME     NULL,
    `last_error`          VARCHAR(500) NULL,
    `provider_message_id` VARCHAR(255) NULL,
    `delivery_status`     VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    `delivered_at`        DATETIME     NULL,
    `sent_at`             DATETIME     NULL,
    `created_at`          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted_at`          DATETIME     NULL,
    `version`             INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_dunning_bill` (`tenant_id`, `bill_id`),
    KEY `idx_dunning_due` (`status`, `next_attempt_at`),
    KEY `idx_dunning_provider` (`provider_message_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='催缴消息发件箱';
