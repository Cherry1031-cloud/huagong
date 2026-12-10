-- KPI scoring: metric weights, period scores, employee summary, performance
-- coefficient and performance pay.

CREATE TABLE `hr_performance_metric` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `code`           VARCHAR(50)   NOT NULL,
    `name`           VARCHAR(100)  NOT NULL,
    `data_source`    VARCHAR(50)   NOT NULL,
    `unit`           VARCHAR(20)   NULL,
    `weight`         DECIMAL(6,4)  NOT NULL DEFAULT 0,
    `default_target` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `direction`      VARCHAR(20)   NOT NULL DEFAULT 'HIGHER_BETTER',
    `status`         INT           NOT NULL DEFAULT 1,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_performance_metric` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `hr_performance_score` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `employee_id`    BIGINT        NOT NULL,
    `period`         VARCHAR(7)    NOT NULL,
    `metric_code`    VARCHAR(50)   NOT NULL,
    `metric_name`    VARCHAR(100)  NOT NULL,
    `actual_value`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `target_value`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `score`          DECIMAL(8,2)  NOT NULL DEFAULT 0,
    `weight`         DECIMAL(6,4)  NOT NULL DEFAULT 0,
    `weighted_score` DECIMAL(8,2)  NOT NULL DEFAULT 0,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_performance_score` (`tenant_id`, `employee_id`, `period`, `metric_code`),
    KEY `idx_performance_score_period` (`tenant_id`, `period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `hr_performance_summary` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `employee_id`       BIGINT        NOT NULL,
    `employee_no`       VARCHAR(50)   NULL,
    `employee_name`     VARCHAR(100)  NOT NULL,
    `dept_id`           BIGINT        NULL,
    `period`            VARCHAR(7)    NOT NULL,
    `total_score`       DECIMAL(8,2)  NOT NULL DEFAULT 0,
    `grade`             VARCHAR(10)   NOT NULL DEFAULT 'D',
    `coefficient`       DECIMAL(6,2)  NOT NULL DEFAULT 1,
    `performance_base`  DECIMAL(18,2) NOT NULL DEFAULT 0,
    `performance_amount` DECIMAL(18,2) NOT NULL DEFAULT 0,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'CALCULATED',
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_performance_summary` (`tenant_id`, `employee_id`, `period`),
    KEY `idx_performance_summary_period` (`tenant_id`, `period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE `hr_salary_config`
    ADD COLUMN `performance_base` DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `fund_rate`;

ALTER TABLE `hr_payroll`
    ADD COLUMN `performance_coefficient` DECIMAL(6,2) NOT NULL DEFAULT 0 AFTER `commission_amount`,
    ADD COLUMN `performance_amount` DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `performance_coefficient`;

INSERT INTO `hr_performance_metric`
(`id`, `tenant_id`, `code`, `name`, `data_source`, `unit`, `weight`, `default_target`, `direction`, `status`, `remark`) VALUES
(8801, 1, 'CUSTOMER_COUNT',   '新增客户',   'CUSTOMER_COUNT',   '个',   0.1000, 5,      'HIGHER_BETTER', 1, '当月新增客户数'),
(8802, 1, 'LEAD_COUNT',      '新增线索',   'LEAD_COUNT',       '个',   0.1000, 10,     'HIGHER_BETTER', 1, '当月新增线索数'),
(8803, 1, 'FOLLOW_UP_COUNT', '跟进次数',   'FOLLOW_UP_COUNT',  '次',   0.1500, 30,     'HIGHER_BETTER', 1, '当月跟进记录数'),
(8804, 1, 'CONTRACT_COUNT',  '合同数量',   'CONTRACT_COUNT',   '份',   0.1500, 5,      'HIGHER_BETTER', 1, '当月签订合同数'),
(8805, 1, 'CONTRACT_AMOUNT', '合同金额',   'CONTRACT_AMOUNT',  '元',   0.2000, 100000, 'HIGHER_BETTER', 1, '当月合同总额'),
(8806, 1, 'RECEIPT_AMOUNT',  '回款金额',   'RECEIPT_AMOUNT',   '元',   0.1500, 80000,  'HIGHER_BETTER', 1, '当月回款金额'),
(8807, 1, 'COMMISSION_AMOUNT','提成金额',  'COMMISSION_AMOUNT','元',   0.1000, 5000,   'HIGHER_BETTER', 1, '当月提成金额'),
(8808, 1, 'ABSENT_DAYS',     '缺勤天数',   'ABSENT_DAYS',      '天',   0.0500, 0,      'LOWER_BETTER',  1, '当月缺勤天数');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(7770, 1, 7000, 'performance_kpi', '绩效考核', 'C', '/performance/kpi',
 'view.performance_kpi', NULL, 'hr:performance:query', 'carbon:chart-line', 7, 1, 1, 0, 1),
(7771, 1, 7770, 'performance_kpi_metric', '指标配置', 'F', '', '', NULL,
 'hr:performance:update', NULL, 1, 0, 0, 0, 1),
(7772, 1, 7770, 'performance_kpi_generate', '生成绩效', 'F', '', '', NULL,
 'hr:performance:generate', NULL, 2, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2) AND m.`id` IN (7770, 7771, 7772);
