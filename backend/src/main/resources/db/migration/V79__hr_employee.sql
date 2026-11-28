CREATE TABLE `hr_employee` (
    `id`               BIGINT       NOT NULL,
    `tenant_id`        BIGINT       NOT NULL,
    `employee_no`      VARCHAR(50)  NOT NULL,
    `name`             VARCHAR(100) NOT NULL,
    `gender`           VARCHAR(10)  NULL,
    `phone`            VARCHAR(32)  NULL,
    `email`            VARCHAR(128) NULL,
    `id_card`          VARCHAR(32)  NULL,
    `company_id`       BIGINT       NULL,
    `dept_id`          BIGINT       NULL,
    `post_id`          BIGINT       NULL,
    `user_id`          BIGINT       NULL,
    `hire_date`        DATE         NULL,
    `status`           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    `address`          VARCHAR(255) NULL,
    `emergency_contact` VARCHAR(100) NULL,
    `emergency_phone`  VARCHAR(32)  NULL,
    `remark`           VARCHAR(500) NULL,
    `created_at`       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)  NULL,
    `version`          INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_employee_no` (`tenant_id`, `employee_no`),
    KEY `idx_employee_company` (`tenant_id`, `company_id`),
    KEY `idx_employee_dept` (`tenant_id`, `dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `hr_employee_contract` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL,
    `employee_id`   BIGINT       NOT NULL,
    `contract_no`   VARCHAR(50)  NOT NULL,
    `contract_type` VARCHAR(20)  NOT NULL DEFAULT 'FIXED',
    `start_date`    DATE         NULL,
    `end_date`      DATE         NULL,
    `status`        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    `remark`        VARCHAR(500) NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)  NULL,
    `version`       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_contract_employee` (`tenant_id`, `employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `hr_employee_change` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL,
    `employee_id`    BIGINT       NOT NULL,
    `change_type`    VARCHAR(20)  NOT NULL,
    `effective_date` DATE         NULL,
    `from_dept_id`   BIGINT       NULL,
    `to_dept_id`     BIGINT       NULL,
    `from_post_id`   BIGINT       NULL,
    `to_post_id`     BIGINT       NULL,
    `reason`         VARCHAR(500) NULL,
    `status`         VARCHAR(20)  NOT NULL DEFAULT 'DONE',
    `created_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)  NULL,
    `version`        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_change_employee` (`tenant_id`, `employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), t.`id`, 7000, 'performance_employee', '员工档案', 'C',
       '/performance/employee', 'view.performance_employee', NULL,
       'hr:employee:query', 'carbon:user-profile', 1, 1, 1, 0, 1
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL;

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`code` = 'R_SUPER'
WHERE m.`route_name` = 'performance_employee';
