-- Online payment orders for tenant subscription bills.

CREATE TABLE `sys_tenant_payment_order` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `bill_id`           BIGINT        NOT NULL,
    `order_no`          VARCHAR(64)   NOT NULL,
    `channel`           VARCHAR(20)   NOT NULL,
    `amount`            DECIMAL(18,4) NOT NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `pay_url`           VARCHAR(1000) NULL,
    `provider_trade_no` VARCHAR(128)  NULL,
    `callback_payload`  TEXT          NULL,
    `paid_at`           DATETIME      NULL,
    `created_at`        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted_at`        DATETIME      NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_order_no` (`tenant_id`, `order_no`),
    KEY `idx_payment_bill` (`tenant_id`, `bill_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='租户订阅支付订单';
