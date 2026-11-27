-- TOTP two-factor authentication. Secrets are encrypted at rest; recovery
-- codes are stored as SHA-256 hashes.

CREATE TABLE `sys_user_mfa` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL,
    `user_id`        BIGINT       NOT NULL,
    `secret`         VARCHAR(255) NOT NULL,
    `enabled`        TINYINT      NOT NULL DEFAULT 0,
    `recovery_codes` TEXT         NULL,
    `confirmed_at`   DATETIME     NULL,
    `created_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted_at`     DATETIME     NULL,
    `version`        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_mfa_tenant_user` (`tenant_id`, `user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户两步验证';
