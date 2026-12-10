-- Employee-level KPI targets and performance confirmation/lock.

CREATE TABLE `hr_performance_target` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `employee_id`   BIGINT        NOT NULL,
    `period`        VARCHAR(7)    NOT NULL,
    `metric_code`   VARCHAR(50)   NOT NULL,
    `target_value`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_performance_target` (`tenant_id`, `employee_id`, `period`, `metric_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE `hr_performance_summary`
    ADD COLUMN `confirmed_at` DATETIME(3) NULL AFTER `status`,
    ADD COLUMN `confirmed_by` BIGINT NULL AFTER `confirmed_at`,
    ADD COLUMN `locked_at` DATETIME(3) NULL AFTER `confirmed_by`,
    ADD COLUMN `locked_by` BIGINT NULL AFTER `locked_at`;
