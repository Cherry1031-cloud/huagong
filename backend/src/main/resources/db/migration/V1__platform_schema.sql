-- M0 platform schema. MySQL 8.0, utf8mb4.

CREATE TABLE `sys_dept` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `parent_id`   BIGINT       NOT NULL DEFAULT 0,
    `name`        VARCHAR(64)  NOT NULL,
    `code`        VARCHAR(64)  NOT NULL,
    `leader`      VARCHAR(64)  NULL,
    `phone`       VARCHAR(32)  NULL,
    `sort`        INT          NOT NULL DEFAULT 0,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dept_tenant_code` (`tenant_id`, `code`),
    KEY `idx_dept_parent` (`tenant_id`, `parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_post` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `code`        VARCHAR(64)  NOT NULL,
    `name`        VARCHAR(64)  NOT NULL,
    `sort`        INT          NOT NULL DEFAULT 0,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_post_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_user` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL DEFAULT 1,
    `username`       VARCHAR(64)  NOT NULL,
    `password_hash`  VARCHAR(100) NOT NULL,
    `real_name`      VARCHAR(64)  NULL,
    `nickname`       VARCHAR(64)  NULL,
    `phone`          VARCHAR(32)  NULL,
    `email`          VARCHAR(128) NULL,
    `avatar`         VARCHAR(255) NULL,
    `dept_id`        BIGINT       NULL,
    `post_id`        BIGINT       NULL,
    `status`         TINYINT      NOT NULL DEFAULT 1,
    `last_login_at`  DATETIME(3)  NULL,
    `last_login_ip`  VARCHAR(64)  NULL,
    `created_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)  NULL,
    `version`        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_tenant_username` (`tenant_id`, `username`),
    KEY `idx_user_dept` (`tenant_id`, `dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_role` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `code`        VARCHAR(64)  NOT NULL,
    `name`        VARCHAR(64)  NOT NULL,
    `data_scope`  VARCHAR(20)  NOT NULL DEFAULT 'SELF',
    `sort`        INT          NOT NULL DEFAULT 0,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `remark`      VARCHAR(255) NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_menu` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `parent_id`   BIGINT       NOT NULL DEFAULT 0,
    `route_name`  VARCHAR(64)  NOT NULL,
    `title`       VARCHAR(64)  NOT NULL,
    `type`        CHAR(1)      NOT NULL DEFAULT 'C' COMMENT 'M directory, C menu, F button',
    `path`        VARCHAR(200) NOT NULL DEFAULT '',
    `component`   VARCHAR(200) NOT NULL DEFAULT '',
    `redirect`    VARCHAR(200) NULL,
    `permission`  VARCHAR(100) NULL,
    `icon`        VARCHAR(100) NULL,
    `sort`        INT          NOT NULL DEFAULT 0,
    `visible`     TINYINT      NOT NULL DEFAULT 1,
    `keep_alive`  TINYINT      NOT NULL DEFAULT 1,
    `constant`    TINYINT      NOT NULL DEFAULT 0,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_menu_tenant_route` (`tenant_id`, `route_name`),
    KEY `idx_menu_parent` (`tenant_id`, `parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_user_role` (
    `tenant_id`  BIGINT      NOT NULL DEFAULT 1,
    `user_id`    BIGINT      NOT NULL,
    `role_id`    BIGINT      NOT NULL,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`user_id`, `role_id`),
    KEY `idx_user_role_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_role_menu` (
    `tenant_id`  BIGINT      NOT NULL DEFAULT 1,
    `role_id`    BIGINT      NOT NULL,
    `menu_id`    BIGINT      NOT NULL,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`role_id`, `menu_id`),
    KEY `idx_role_menu_menu` (`menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_role_dept` (
    `tenant_id`  BIGINT      NOT NULL DEFAULT 1,
    `role_id`    BIGINT      NOT NULL,
    `dept_id`    BIGINT      NOT NULL,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`role_id`, `dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_dict_type` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `type`        VARCHAR(64)  NOT NULL,
    `name`        VARCHAR(64)  NOT NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `remark`      VARCHAR(255) NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_type_tenant_type` (`tenant_id`, `type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_dict_item` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `type`        VARCHAR(64)  NOT NULL,
    `label`       VARCHAR(100) NOT NULL,
    `value`       VARCHAR(100) NOT NULL,
    `sort`        INT          NOT NULL DEFAULT 0,
    `color`       VARCHAR(32)  NULL,
    `status`      TINYINT      NOT NULL DEFAULT 1,
    `remark`      VARCHAR(255) NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dict_item_tenant_type_value` (`tenant_id`, `type`, `value`),
    KEY `idx_dict_item_type` (`tenant_id`, `type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_config` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL DEFAULT 1,
    `config_key`   VARCHAR(100) NOT NULL,
    `config_value` TEXT         NULL,
    `remark`       VARCHAR(255) NULL,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_config_tenant_key` (`tenant_id`, `config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_file` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL DEFAULT 1,
    `bucket`         VARCHAR(64)  NOT NULL DEFAULT 'local',
    `object_key`     VARCHAR(255) NOT NULL,
    `original_name`  VARCHAR(255) NOT NULL,
    `size`           BIGINT       NOT NULL DEFAULT 0,
    `content_type`   VARCHAR(100) NULL,
    `sha256`         CHAR(64)     NULL,
    `uploader_id`    BIGINT       NULL,
    `created_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)  NULL,
    `version`        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_file_uploader` (`tenant_id`, `uploader_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_audit_log` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL DEFAULT 1,
    `module`        VARCHAR(64)  NOT NULL,
    `action`        VARCHAR(64)  NOT NULL,
    `method`        VARCHAR(10)  NULL,
    `path`          VARCHAR(255) NULL,
    `target_id`     VARCHAR(64)  NULL,
    `before_json`   JSON         NULL,
    `after_json`    JSON         NULL,
    `operator_id`   BIGINT       NULL,
    `operator_name` VARCHAR(64)  NULL,
    `ip`            VARCHAR(64)  NULL,
    `ua`            VARCHAR(500) NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_audit_created` (`tenant_id`, `created_at`),
    KEY `idx_audit_operator` (`operator_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_login_log` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL DEFAULT 1,
    `username`   VARCHAR(64)  NOT NULL,
    `ip`         VARCHAR(64)  NULL,
    `ua`         VARCHAR(500) NULL,
    `success`    TINYINT      NOT NULL DEFAULT 1,
    `message`    VARCHAR(255) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_login_log_created` (`tenant_id`, `created_at`),
    KEY `idx_login_log_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_number_rule` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL DEFAULT 1,
    `code`           VARCHAR(64)  NOT NULL,
    `name`           VARCHAR(100) NOT NULL,
    `prefix`         VARCHAR(20)  NOT NULL DEFAULT '',
    `date_pattern`   VARCHAR(20)  NOT NULL DEFAULT 'yyyyMMdd',
    `seq_length`     INT          NOT NULL DEFAULT 4,
    `reset_cycle`    VARCHAR(10)  NOT NULL DEFAULT 'DAILY' COMMENT 'DAILY, MONTHLY, YEARLY, NEVER',
    `current_seq`    BIGINT       NOT NULL DEFAULT 0,
    `current_period` VARCHAR(20)  NOT NULL DEFAULT '',
    `status`         TINYINT      NOT NULL DEFAULT 1,
    `created_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)  NULL,
    `version`        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_number_rule_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
