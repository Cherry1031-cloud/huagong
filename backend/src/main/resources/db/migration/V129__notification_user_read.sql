-- Shared notifications (user_id NULL) need a per-user read marker so that one
-- user reading a low-stock/batch notice does not mark it read for everyone.

CREATE TABLE IF NOT EXISTS `sys_notification_read` (
    `id`              BIGINT      NOT NULL,
    `tenant_id`       BIGINT      NOT NULL DEFAULT 1,
    `notification_id` BIGINT      NOT NULL,
    `user_id`         BIGINT      NOT NULL,
    `read_at`         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_notification_read_user` (`tenant_id`, `notification_id`, `user_id`),
    KEY `idx_notification_read_user` (`tenant_id`, `user_id`, `read_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
