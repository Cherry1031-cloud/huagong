-- DingTalk-style attendance: shifts, attendance groups, multi-slot punches, daily results and attendance applications.

CREATE TABLE `hr_shift` (
    `id`                 BIGINT       NOT NULL,
    `tenant_id`          BIGINT       NOT NULL,
    `name`               VARCHAR(100) NOT NULL,
    `shift_type`         VARCHAR(10)  NOT NULL DEFAULT 'FIXED',
    `work_start`         TIME         NOT NULL,
    `work_end`           TIME         NOT NULL,
    `segments`           TEXT         NULL COMMENT '多段卡 JSON: [{"start":"09:00","end":"12:00"}]，为空则按 work_start/work_end 单段',
    `flex_start_minutes` INT          NOT NULL DEFAULT 0,
    `flex_end_minutes`   INT          NOT NULL DEFAULT 0,
    `work_days`          VARCHAR(20)  NOT NULL DEFAULT '1,2,3,4,5' COMMENT '工作日 ISO 1=周一..7=周日',
    `color`              VARCHAR(20)  NULL,
    `status`             INT          NOT NULL DEFAULT 1,
    `sort`               INT          NOT NULL DEFAULT 0,
    `created_at`         DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`         DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`         DATETIME(3)  NULL,
    `version`            INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_shift_tenant_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考勤班次';

CREATE TABLE `hr_attendance_group` (
    `id`                           BIGINT       NOT NULL,
    `tenant_id`                    BIGINT       NOT NULL,
    `name`                         VARCHAR(100) NOT NULL,
    `shift_id`                     BIGINT       NULL,
    `clock_methods`                VARCHAR(100) NOT NULL DEFAULT 'WIFI,LOCATION,FIELD' COMMENT 'WIFI,LOCATION,FIELD',
    `wifi_ssids`                   VARCHAR(1000) NULL,
    `wifi_bssids`                  VARCHAR(2000) NULL,
    `allowed_ip_cidrs`             VARCHAR(1000) NULL,
    `locations`                    TEXT         NULL COMMENT '打卡地点 JSON: [{"name":"总部","address":"...","latitude":36.6,"longitude":117.0,"radius":200}]',
    `field_enabled`                TINYINT(1)   NOT NULL DEFAULT 1,
    `field_need_reason`            TINYINT(1)   NOT NULL DEFAULT 1,
    `late_grace_minutes`           INT          NOT NULL DEFAULT 0,
    `early_grace_minutes`          INT          NOT NULL DEFAULT 0,
    `overtime_enabled`             TINYINT(1)   NOT NULL DEFAULT 1,
    `overtime_threshold_minutes`   INT          NOT NULL DEFAULT 30,
    `allow_makeup`                 TINYINT(1)   NOT NULL DEFAULT 1,
    `is_default`                   TINYINT(1)   NOT NULL DEFAULT 0,
    `status`                       INT          NOT NULL DEFAULT 1,
    `sort`                         INT          NOT NULL DEFAULT 0,
    `created_at`                   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`                   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`                   DATETIME(3)  NULL,
    `version`                      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_tenant_name` (`tenant_id`, `name`),
    KEY `idx_group_tenant_default` (`tenant_id`, `is_default`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考勤组';

CREATE TABLE `hr_attendance_group_member` (
    `id`         BIGINT      NOT NULL,
    `tenant_id`  BIGINT      NOT NULL,
    `group_id`   BIGINT      NOT NULL,
    `user_id`    BIGINT      NOT NULL,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3) NULL,
    `version`    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_member_user` (`tenant_id`, `user_id`),
    KEY `idx_group_member_group` (`tenant_id`, `group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考勤组人员';

ALTER TABLE `hr_attendance_clock`
    DROP INDEX `uk_clock_user_date_type`,
    ADD COLUMN `group_id`  BIGINT        NULL AFTER `location_id`,
    ADD COLUMN `shift_id`  BIGINT        NULL AFTER `group_id`,
    ADD COLUMN `slot_no`   INT           NOT NULL DEFAULT 1 AFTER `clock_type`,
    ADD COLUMN `slot_label` VARCHAR(30)  NULL AFTER `slot_no`,
    ADD COLUMN `source`    VARCHAR(20)   NULL COMMENT 'WIFI/LOCATION/FIELD/MAKEUP' AFTER `method`,
    ADD COLUMN `latitude`  DECIMAL(10, 7) NULL AFTER `source_ip`,
    ADD COLUMN `longitude` DECIMAL(10, 7) NULL AFTER `latitude`,
    ADD COLUMN `address`   VARCHAR(255)  NULL AFTER `longitude`,
    ADD COLUMN `device`    VARCHAR(100)  NULL AFTER `address`,
    ADD UNIQUE KEY `uk_clock_user_date_slot` (`tenant_id`, `user_id`, `work_date`, `clock_type`, `slot_no`);

UPDATE `hr_attendance_clock`
SET `source` = CASE WHEN `method` = 'FIELD' THEN 'FIELD' ELSE 'WIFI' END
WHERE `source` IS NULL;

CREATE TABLE `hr_attendance_day` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL,
    `user_id`          BIGINT        NOT NULL,
    `work_date`        DATE          NOT NULL,
    `group_id`         BIGINT        NULL,
    `shift_id`         BIGINT        NULL,
    `day_type`         VARCHAR(20)   NOT NULL DEFAULT 'WORKDAY' COMMENT 'WORKDAY/REST/HOLIDAY/LEAVE',
    `status`           VARCHAR(20)   NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/LATE/EARLY/LATE_EARLY/MISSING/ABSENT/LEAVE/REST/HOLIDAY',
    `in_time`          DATETIME      NULL,
    `out_time`         DATETIME      NULL,
    `late_minutes`     INT           NOT NULL DEFAULT 0,
    `early_minutes`    INT           NOT NULL DEFAULT 0,
    `absent_minutes`   INT           NOT NULL DEFAULT 0,
    `work_minutes`     INT           NOT NULL DEFAULT 0,
    `overtime_minutes` INT           NOT NULL DEFAULT 0,
    `missing_count`    INT           NOT NULL DEFAULT 0,
    `leave_days`       DECIMAL(6, 2) NOT NULL DEFAULT 0,
    `remark`           VARCHAR(255)  NULL,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`       DATETIME(3)   NULL,
    `version`          INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_day_user_date` (`tenant_id`, `user_id`, `work_date`),
    KEY `idx_day_tenant_date` (`tenant_id`, `work_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考勤日结果';

CREATE TABLE `hr_attendance_apply` (
    `id`                   BIGINT        NOT NULL,
    `tenant_id`            BIGINT        NOT NULL,
    `code`                 VARCHAR(40)   NOT NULL,
    `user_id`              BIGINT        NOT NULL,
    `apply_type`           VARCHAR(20)   NOT NULL COMMENT 'MAKEUP/OVERTIME/OUTING/TRIP',
    `apply_date`           DATE          NOT NULL,
    `start_time`           DATETIME      NULL,
    `end_time`             DATETIME      NULL,
    `slot_no`              INT           NULL COMMENT '补卡对应班次段',
    `clock_type`           VARCHAR(10)   NULL COMMENT '补卡类型 IN/OUT',
    `duration`             DECIMAL(8, 2) NULL COMMENT '加班小时数/外出天数',
    `reason`               VARCHAR(500)  NOT NULL,
    `status`               VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `approval_instance_id` BIGINT        NULL,
    `remark`               VARCHAR(255)  NULL,
    `created_at`           DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`           DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`           DATETIME(3)   NULL,
    `version`              INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_attendance_apply_code` (`tenant_id`, `code`),
    KEY `idx_apply_user_date` (`tenant_id`, `user_id`, `apply_date`),
    KEY `idx_apply_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考勤申请（补卡/加班/外出/出差）';

-- Default shift and default attendance group for the initial tenant.
INSERT INTO `hr_shift`
(`id`, `tenant_id`, `name`, `shift_type`, `work_start`, `work_end`, `segments`,
 `flex_start_minutes`, `flex_end_minutes`, `work_days`, `color`, `status`, `sort`)
VALUES
(1, 1, '标准班次（09:00-18:00）', 'FLEX', '09:00:00', '18:00:00', NULL,
 30, 0, '1,2,3,4,5', '#1677ff', 1, 1);

INSERT INTO `hr_attendance_group`
(`id`, `tenant_id`, `name`, `shift_id`, `clock_methods`, `wifi_ssids`, `wifi_bssids`, `allowed_ip_cidrs`,
 `locations`, `field_enabled`, `field_need_reason`, `late_grace_minutes`, `early_grace_minutes`,
 `overtime_enabled`, `overtime_threshold_minutes`, `allow_makeup`, `is_default`, `status`, `sort`)
VALUES
(1, 1, '默认考勤组', 1, 'WIFI,FIELD', NULL, NULL, '127.0.0.1/32,::1/128',
 NULL, 1, 1, 0, 0, 1, 30, 1, 1, 1, 1);
