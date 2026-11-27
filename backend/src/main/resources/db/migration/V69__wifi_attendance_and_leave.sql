-- Wi-Fi attendance clock, attendance settings/holiday calendar and leave requests.

CREATE TABLE `hr_attendance_setting` (
    `id`                   BIGINT       NOT NULL,
    `tenant_id`            BIGINT       NOT NULL,
    `work_start`           TIME         NOT NULL DEFAULT '09:00:00',
    `work_end`             TIME         NOT NULL DEFAULT '18:00:00',
    `flex_minutes`         INT          NOT NULL DEFAULT 30,
    `company_network_name` VARCHAR(100) NULL,
    `allowed_ip_cidrs`     VARCHAR(1000) NULL,
    `allowed_ssids`        VARCHAR(1000) NULL,
    `allowed_bssids`       VARCHAR(2000) NULL,
    `created_at`           DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`           DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`           DATETIME(3)  NULL,
    `version`              INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_attendance_setting_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考勤设置';

INSERT INTO `hr_attendance_setting`
(`id`, `tenant_id`, `work_start`, `work_end`, `flex_minutes`, `company_network_name`,
 `allowed_ip_cidrs`, `allowed_ssids`, `allowed_bssids`)
VALUES (1, 1, '09:00:00', '18:00:00', 30, '公司 Wi-Fi',
        '127.0.0.1/32,::1/128', NULL, NULL);

CREATE TABLE `hr_holiday` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL,
    `holiday_date` DATE         NOT NULL,
    `name`         VARCHAR(100) NOT NULL,
    `type`         VARCHAR(20)  NOT NULL DEFAULT 'HOLIDAY',
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_holiday_tenant_date` (`tenant_id`, `holiday_date`),
    KEY `idx_holiday_tenant_date` (`tenant_id`, `holiday_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='节假日/调休工作日';

CREATE TABLE `hr_attendance_clock` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL,
    `user_id`     BIGINT       NOT NULL,
    `work_date`   DATE         NOT NULL,
    `clock_type`  VARCHAR(10)  NOT NULL,
    `clock_time`  DATETIME     NOT NULL,
    `method`      VARCHAR(20)  NOT NULL,
    `source_ip`   VARCHAR(64)  NULL,
    `wifi_ssid`   VARCHAR(100) NULL,
    `wifi_bssid`  VARCHAR(64)  NULL,
    `location_id` BIGINT       NULL,
    `reason`      VARCHAR(500) NULL,
    `status`      VARCHAR(20)  NOT NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_clock_user_date_type` (`tenant_id`, `user_id`, `work_date`, `clock_type`),
    KEY `idx_clock_user_date` (`tenant_id`, `user_id`, `work_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='移动打卡流水';

CREATE TABLE `hr_leave_type` (
    `id`               BIGINT       NOT NULL,
    `tenant_id`        BIGINT       NOT NULL,
    `code`             VARCHAR(30)  NOT NULL,
    `name`             VARCHAR(50)  NOT NULL,
    `annual_quota_days` DECIMAL(6,1) NULL,
    `status`           INT          NOT NULL DEFAULT 1,
    `sort`             INT          NOT NULL DEFAULT 0,
    `created_at`       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)  NULL,
    `version`          INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_leave_type_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='请假类型';

INSERT INTO `hr_leave_type`
(`id`, `tenant_id`, `code`, `name`, `annual_quota_days`, `status`, `sort`) VALUES
(1, 1, 'ANNUAL',  '年假', 5.0, 1, 1),
(2, 1, 'SICK',    '病假', NULL, 1, 2),
(3, 1, 'PERSONAL','事假', NULL, 1, 3),
(4, 1, 'COMP',    '调休', NULL, 1, 4);

CREATE TABLE `hr_leave_request` (
    `id`                   BIGINT       NOT NULL,
    `tenant_id`            BIGINT       NOT NULL,
    `code`                 VARCHAR(40)  NOT NULL,
    `user_id`              BIGINT       NOT NULL,
    `type_id`              BIGINT       NOT NULL,
    `type_name`            VARCHAR(50)  NOT NULL,
    `start_date`           DATE         NOT NULL,
    `end_date`             DATE         NOT NULL,
    `days`                 DECIMAL(6,2) NOT NULL,
    `reason`               VARCHAR(500) NOT NULL,
    `status`               VARCHAR(20)  NOT NULL,
    `approval_instance_id` BIGINT       NULL,
    `created_at`           DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`           DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`           DATETIME(3)  NULL,
    `version`              INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_leave_code` (`tenant_id`, `code`),
    KEY `idx_leave_user_date` (`tenant_id`, `user_id`, `start_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='请假申请';

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(9490, 1, 9000, 'mobile_attendance', '考勤打卡', 'C', '/m/attendance', 'view.mobile_attendance', NULL, NULL, 'carbon:time', 9, 0, 1, 0, 1),
(9495, 1, 9000, 'mobile_leave',      '请假',     'C', '/m/leave',      'view.mobile_leave',      NULL, NULL, 'carbon:calendar', 10, 0, 1, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`tenant_id` = 1 AND m.`id` IN (9490, 9495);
