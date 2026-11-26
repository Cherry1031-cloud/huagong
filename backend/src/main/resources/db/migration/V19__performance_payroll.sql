-- M5 performance commission and payroll.

CREATE TABLE `fin_commission_rule` (
    `id`         BIGINT        NOT NULL,
    `tenant_id`  BIGINT        NOT NULL DEFAULT 1,
    `name`       VARCHAR(100)  NOT NULL,
    `min_profit` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `max_profit` DECIMAL(18,4) NULL,
    `rate`       DECIMAL(6,4)  NOT NULL,
    `status`     INT           NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500)  NULL,
    `created_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)   NULL,
    `version`    INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_commission_rule_profit` (`tenant_id`, `min_profit`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `fin_commission` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `contract_id`    BIGINT        NOT NULL,
    `contract_code`  VARCHAR(50)   NOT NULL,
    `contract_title` VARCHAR(200)  NULL,
    `user_id`        BIGINT        NOT NULL,
    `gross_profit`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `rate`           DECIMAL(6,4)  NOT NULL DEFAULT 0,
    `amount`         DECIMAL(18,4) NOT NULL DEFAULT 0,
    `period`         VARCHAR(7)    NOT NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_commission_contract` (`tenant_id`, `contract_id`),
    KEY `idx_commission_user_period` (`tenant_id`, `user_id`, `period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `hr_salary_config` (
    `id`          BIGINT        NOT NULL,
    `tenant_id`   BIGINT        NOT NULL DEFAULT 1,
    `user_id`     BIGINT        NOT NULL,
    `base_salary` DECIMAL(18,2) NOT NULL DEFAULT 0,
    `status`      INT           NOT NULL DEFAULT 1,
    `remark`      VARCHAR(500)  NULL,
    `created_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)   NULL,
    `version`     INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_salary_user` (`tenant_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `hr_payroll` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `period`            VARCHAR(7)    NOT NULL,
    `user_id`           BIGINT        NOT NULL,
    `base_salary`       DECIMAL(18,2) NOT NULL DEFAULT 0,
    `commission_amount` DECIMAL(18,2) NOT NULL DEFAULT 0,
    `bonus_amount`      DECIMAL(18,2) NOT NULL DEFAULT 0,
    `deduction_amount`  DECIMAL(18,2) NOT NULL DEFAULT 0,
    `net_amount`        DECIMAL(18,2) NOT NULL DEFAULT 0,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payroll_period_user` (`tenant_id`, `period`, `user_id`),
    KEY `idx_payroll_period` (`tenant_id`, `period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `fin_commission_rule`
(`id`, `tenant_id`, `name`, `min_profit`, `max_profit`, `rate`, `status`, `remark`) VALUES
(1, 1, '默认阶梯 3%', 0, 10000, 0.0300, 1, '毛利 1 万以内'),
(2, 1, '默认阶梯 5%', 10000, 50000, 0.0500, 1, '毛利 1-5 万'),
(3, 1, '默认阶梯 8%', 50000, NULL, 0.0800, 1, '毛利 5 万以上');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(7000, 1, 0,    'performance', '绩效工资', 'M', '/performance', 'layout.base', NULL, NULL, 'carbon:badge', 7, 1, 1, 0, 1),
(7100, 1, 7000, 'performance_commission_rule', '提成规则', 'C', '/performance/commission-rule', 'view.performance_commission_rule', NULL, 'fin:rule:query',    'carbon:rule',      1, 1, 1, 0, 1),
(7200, 1, 7000, 'performance_commission',      '提成明细', 'C', '/performance/commission',      'view.performance_commission',      NULL, 'fin:commission:query', 'carbon:percentage', 2, 1, 1, 0, 1),
(7300, 1, 7000, 'performance_salary',          '员工薪资', 'C', '/performance/salary',          'view.performance_salary',          NULL, 'hr:salary:query',    'carbon:user-profile', 3, 1, 1, 0, 1),
(7400, 1, 7000, 'performance_payroll',         '工资单',   'C', '/performance/payroll',         'view.performance_payroll',         NULL, 'hr:payroll:query',   'carbon:wallet',     4, 1, 1, 0, 1),
(7110, 1, 7100, 'performance_commission_rule_query',  '查询', 'F', '', '', NULL, 'fin:rule:query',  NULL, 1, 0, 0, 0, 1),
(7111, 1, 7100, 'performance_commission_rule_create', '新增', 'F', '', '', NULL, 'fin:rule:create', NULL, 2, 0, 0, 0, 1),
(7112, 1, 7100, 'performance_commission_rule_update', '修改', 'F', '', '', NULL, 'fin:rule:update', NULL, 3, 0, 0, 0, 1),
(7113, 1, 7100, 'performance_commission_rule_delete', '删除', 'F', '', '', NULL, 'fin:rule:delete', NULL, 4, 0, 0, 0, 1),
(7210, 1, 7200, 'performance_commission_query', '查询', 'F', '', '', NULL, 'fin:commission:query', NULL, 1, 0, 0, 0, 1),
(7310, 1, 7300, 'performance_salary_query',  '查询', 'F', '', '', NULL, 'hr:salary:query',  NULL, 1, 0, 0, 0, 1),
(7311, 1, 7300, 'performance_salary_create', '新增', 'F', '', '', NULL, 'hr:salary:create', NULL, 2, 0, 0, 0, 1),
(7312, 1, 7300, 'performance_salary_update', '修改', 'F', '', '', NULL, 'hr:salary:update', NULL, 3, 0, 0, 0, 1),
(7313, 1, 7300, 'performance_salary_delete', '删除', 'F', '', '', NULL, 'hr:salary:delete', NULL, 4, 0, 0, 0, 1),
(7410, 1, 7400, 'performance_payroll_query',    '查询', 'F', '', '', NULL, 'hr:payroll:query',    NULL, 1, 0, 0, 0, 1),
(7411, 1, 7400, 'performance_payroll_generate', '生成', 'F', '', '', NULL, 'hr:payroll:generate', NULL, 2, 0, 0, 0, 1),
(7412, 1, 7400, 'performance_payroll_update',   '修改', 'F', '', '', NULL, 'hr:payroll:update',   NULL, 3, 0, 0, 0, 1),
(7413, 1, 7400, 'performance_payroll_pay',      '发放', 'F', '', '', NULL, 'hr:payroll:pay',      NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (7000, 7100, 7200, 7300, 7400, 7110, 7111, 7112, 7113, 7210, 7310, 7311, 7312, 7313, 7410, 7411, 7412, 7413);
