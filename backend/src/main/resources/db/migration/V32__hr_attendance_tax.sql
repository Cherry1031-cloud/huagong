-- M16-01 attendance, social insurance and individual income tax.

ALTER TABLE `hr_salary_config`
    ADD COLUMN `social_base` DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `base_salary`,
    ADD COLUMN `social_rate` DECIMAL(8,4)  NOT NULL DEFAULT 0 AFTER `social_base`,
    ADD COLUMN `fund_base`   DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `social_rate`,
    ADD COLUMN `fund_rate`   DECIMAL(8,4)  NOT NULL DEFAULT 0 AFTER `fund_base`;

ALTER TABLE `hr_payroll`
    ADD COLUMN `standard_days`        DECIMAL(8,2)  NOT NULL DEFAULT 0 AFTER `base_salary`,
    ADD COLUMN `attendance_days`      DECIMAL(8,2)  NOT NULL DEFAULT 0 AFTER `standard_days`,
    ADD COLUMN `attendance_deduction` DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `attendance_days`,
    ADD COLUMN `social_insurance`     DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `commission_amount`,
    ADD COLUMN `housing_fund`         DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `social_insurance`,
    ADD COLUMN `income_tax`           DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `housing_fund`,
    ADD COLUMN `gross_amount`         DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `income_tax`;

CREATE TABLE `hr_attendance` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `period`         VARCHAR(7)    NOT NULL,
    `user_id`        BIGINT        NOT NULL,
    `standard_days`  DECIMAL(8,2)  NOT NULL DEFAULT 21.75,
    `attendance_days` DECIMAL(8,2) NOT NULL DEFAULT 0,
    `leave_days`     DECIMAL(8,2)  NOT NULL DEFAULT 0,
    `absent_days`    DECIMAL(8,2)  NOT NULL DEFAULT 0,
    `overtime_hours` DECIMAL(8,2)  NOT NULL DEFAULT 0,
    `late_count`     INT           NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_attendance_period_user` (`tenant_id`, `period`, `user_id`),
    KEY `idx_attendance_period` (`tenant_id`, `period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(7500, 1, 7000, 'performance_attendance', '考勤管理', 'C', '/performance/attendance', 'view.performance_attendance', NULL, 'hr:attendance:query', 'carbon:calendar-heat', 5, 1, 1, 0, 1),
(7510, 1, 7500, 'performance_attendance_query',  '查询', 'F', '', '', NULL, 'hr:attendance:query',  NULL, 1, 0, 0, 0, 1),
(7511, 1, 7500, 'performance_attendance_create', '新增', 'F', '', '', NULL, 'hr:attendance:create', NULL, 2, 0, 0, 0, 1),
(7512, 1, 7500, 'performance_attendance_update', '修改', 'F', '', '', NULL, 'hr:attendance:update', NULL, 3, 0, 0, 0, 1),
(7513, 1, 7500, 'performance_attendance_delete', '删除', 'F', '', '', NULL, 'hr:attendance:delete', NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (7500, 7510, 7511, 7512, 7513);
