-- WebAuthn / passkey credentials.

CREATE TABLE `sys_user_webauthn` (
    `id`               BIGINT       NOT NULL,
    `tenant_id`        BIGINT       NOT NULL,
    `user_id`          BIGINT       NOT NULL,
    `credential_id`    VARCHAR(255) NOT NULL,
    `name`             VARCHAR(100) NULL,
    `registration_json` MEDIUMTEXT  NOT NULL,
    `sign_count`       BIGINT       NOT NULL DEFAULT 0,
    `transports`       VARCHAR(200) NULL,
    `last_used_at`     DATETIME     NULL,
    `created_at`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted_at`       DATETIME     NULL,
    `version`          INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_webauthn_credential` (`tenant_id`, `credential_id`),
    KEY `idx_webauthn_user` (`tenant_id`, `user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='WebAuthn 凭据';
