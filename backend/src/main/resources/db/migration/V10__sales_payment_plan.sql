-- M1-04 sales payment plans.

CREATE TABLE `sal_payment_plan` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL DEFAULT 1,
    `contract_id`     BIGINT        NOT NULL,
    `seq`             INT           NOT NULL DEFAULT 1,
    `plan_date`       DATE          NOT NULL,
    `ratio`           DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `amount`          DECIMAL(18,4) NOT NULL DEFAULT 0,
    `received_amount` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`          VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `remark`          VARCHAR(500)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_payment_contract` (`tenant_id`, `contract_id`),
    KEY `idx_payment_status` (`tenant_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(3205, 1, 3100, 'sales_payment_query',   '收款计划查询', 'F', '', '', NULL, 'sal:payment:query',   NULL, 6, 0, 0, 0, 1),
(3206, 1, 3100, 'sales_payment_create',  '收款计划新增', 'F', '', '', NULL, 'sal:payment:create',  NULL, 7, 0, 0, 0, 1),
(3207, 1, 3100, 'sales_payment_update',  '收款计划修改', 'F', '', '', NULL, 'sal:payment:update',  NULL, 8, 0, 0, 0, 1),
(3208, 1, 3100, 'sales_payment_delete',  '收款计划删除', 'F', '', '', NULL, 'sal:payment:delete',  NULL, 9, 0, 0, 0, 1),
(3209, 1, 3100, 'sales_payment_receive', '收款登记',     'F', '', '', NULL, 'sal:payment:receive', NULL, 10, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4)
  AND m.`id` IN (3205, 3206, 3207, 3208, 3209);
