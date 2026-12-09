-- In-app report subscriptions: scheduled runs create notification-center items.

CREATE TABLE IF NOT EXISTS `sys_report_subscription` (
    `id`              BIGINT       NOT NULL,
    `tenant_id`       BIGINT       NOT NULL DEFAULT 1,
    `report_code`     VARCHAR(50)  NOT NULL,
    `title`           VARCHAR(100) NOT NULL,
    `cron_expression` VARCHAR(60)  NOT NULL,
    `params_json`     TEXT         NULL,
    `owner_id`        BIGINT       NOT NULL,
    `enabled`         TINYINT      NOT NULL DEFAULT 1,
    `last_run_at`     DATETIME(3)  NULL,
    `created_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)  NULL,
    `version`         INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_report_subscription` (`tenant_id`, `enabled`, `owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
