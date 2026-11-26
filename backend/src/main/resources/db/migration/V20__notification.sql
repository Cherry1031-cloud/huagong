-- M9 notification center.

CREATE TABLE `sys_notification` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL DEFAULT 1,
    `type`       VARCHAR(40)  NOT NULL,
    `title`      VARCHAR(200) NOT NULL,
    `content`    VARCHAR(500) NULL,
    `biz_type`   VARCHAR(30)  NULL,
    `biz_id`     BIGINT       NULL,
    `level`      VARCHAR(10)  NOT NULL DEFAULT 'INFO',
    `read_flag`  TINYINT      NOT NULL DEFAULT 0,
    `user_id`    BIGINT       NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_notification_type_biz` (`tenant_id`, `type`, `biz_id`),
    KEY `idx_notification_read` (`tenant_id`, `read_flag`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
