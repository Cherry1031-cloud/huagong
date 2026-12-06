-- Approval-owned tables for tenant_<id>_approval.

CREATE TABLE `appr_definition` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL,
    `code`       VARCHAR(50)  NOT NULL,
    `name`       VARCHAR(100) NOT NULL,
    `biz_type`   VARCHAR(50)  NOT NULL,
    `status`     INT          NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_appr_definition_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `appr_definition_step` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL,
    `definition_id` BIGINT       NOT NULL,
    `seq`           INT          NOT NULL,
    `name`          VARCHAR(100) NOT NULL,
    `approver_type` VARCHAR(20)  NOT NULL,
    `approver_ref`  VARCHAR(64)  NOT NULL,
    `remark`        VARCHAR(500) NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)  NULL,
    `version`       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_appr_step_definition` (`tenant_id`, `definition_id`, `seq`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `appr_instance` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL,
    `definition_id` BIGINT       NOT NULL,
    `biz_type`      VARCHAR(50)  NOT NULL,
    `biz_id`        BIGINT       NULL,
    `biz_no`        VARCHAR(50)  NULL,
    `title`         VARCHAR(200) NOT NULL,
    `applicant_id`  BIGINT       NOT NULL,
    `status`        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    `current_step`  INT          NOT NULL DEFAULT 1,
    `submitted_at`  DATETIME(3)  NULL,
    `finished_at`   DATETIME(3)  NULL,
    `remark`        VARCHAR(500) NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)  NULL,
    `version`       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_appr_instance_applicant` (`tenant_id`, `applicant_id`),
    KEY `idx_appr_instance_biz` (`tenant_id`, `biz_type`, `biz_id`),
    KEY `idx_appr_instance_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `appr_task` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL,
    `instance_id`   BIGINT       NOT NULL,
    `step_seq`      INT          NOT NULL,
    `step_name`     VARCHAR(100) NOT NULL,
    `approver_type` VARCHAR(20)  NOT NULL,
    `approver_ref`  VARCHAR(64)  NOT NULL,
    `status`        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    `action_at`     DATETIME(3)  NULL,
    `comment`       VARCHAR(500) NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)  NULL,
    `version`       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_appr_task_instance` (`tenant_id`, `instance_id`, `step_seq`),
    KEY `idx_appr_task_approver` (`tenant_id`, `approver_type`, `approver_ref`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `approval_outbox` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL,
    `isolation_mode` VARCHAR(20)  NOT NULL,
    `aggregate_type` VARCHAR(64)  NOT NULL,
    `aggregate_id`   VARCHAR(64)  NOT NULL,
    `event_type`     VARCHAR(100) NOT NULL,
    `payload`        TEXT         NOT NULL,
    `status`         VARCHAR(20)  NOT NULL,
    `attempts`       INT          NOT NULL DEFAULT 0,
    `last_error`     VARCHAR(1000) NULL,
    `created_at`     TIMESTAMP    NOT NULL,
    `published_at`   TIMESTAMP    NULL,
    PRIMARY KEY (`id`),
    KEY `idx_approval_outbox_status` (`status`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
