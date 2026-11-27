-- Tenant subscription bills. Paying a bill extends the tenant expiry date.

CREATE TABLE `sys_tenant_bill` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `bill_no`      VARCHAR(50)   NOT NULL,
    `plan`         VARCHAR(20)   NOT NULL,
    `seats`        INT           NOT NULL,
    `period_start` DATE          NOT NULL,
    `period_end`   DATE          NOT NULL,
    `amount`       DECIMAL(18,4) NOT NULL,
    `status`       VARCHAR(20)   NOT NULL DEFAULT 'UNPAID',
    `paid_at`      DATETIME      NULL,
    `remark`       VARCHAR(500)  NULL,
    `created_at`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted_at`   DATETIME      NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tenant_bill_no` (`tenant_id`, `bill_no`),
    KEY `idx_tenant_bill_tenant` (`tenant_id`, `period_start`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='租户订阅账单';
