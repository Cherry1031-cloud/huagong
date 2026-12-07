-- Permission change audit (templates, role bindings, role permission changes).

CREATE TABLE `sys_permission_change` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL,
    `target_type` VARCHAR(30)  NOT NULL,
    `target_id`   VARCHAR(64)  NOT NULL,
    `actor_id`    BIGINT       NULL,
    `action`      VARCHAR(50)  NOT NULL,
    `before_json` MEDIUMTEXT   NULL,
    `after_json`  MEDIUMTEXT   NULL,
    `ip`          VARCHAR(64)  NULL,
    `ua`          VARCHAR(500) NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_permission_change_tenant_time` (`tenant_id`, `created_at`),
    KEY `idx_permission_change_target` (`tenant_id`, `target_type`, `target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
