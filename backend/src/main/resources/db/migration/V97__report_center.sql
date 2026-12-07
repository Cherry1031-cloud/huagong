-- Report catalog and the first parameterized report definitions.

CREATE TABLE `sys_report_definition` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL DEFAULT 1,
    `code`         VARCHAR(50)  NOT NULL,
    `name`         VARCHAR(100) NOT NULL,
    `category`     VARCHAR(50)  NOT NULL,
    `description`  VARCHAR(500) NULL,
    `handler_key`  VARCHAR(50)  NOT NULL,
    `param_schema` TEXT         NULL,
    `permission`   VARCHAR(100) NOT NULL DEFAULT 'report:query',
    `sort`         INT          NOT NULL DEFAULT 0,
    `status`       TINYINT      NOT NULL DEFAULT 1,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_report_code` (`tenant_id`, `code`),
    KEY `idx_report_category` (`tenant_id`, `category`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_report_definition`
(`id`, `tenant_id`, `code`, `name`, `category`, `description`, `handler_key`,
 `param_schema`, `permission`, `sort`, `status`) VALUES
(7100, 1, 'SALES_CONTRACT_LIST', '销售合同明细', '销售',
 '按关键字、状态和签约日期查询合同金额明细', 'SALES_CONTRACT_LIST',
 '[{"key":"keyword","label":"关键字","type":"STRING","required":false},{"key":"status","label":"状态","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 1, 1),
(7110, 1, 'PURCHASE_ORDER_LIST', '采购订单明细', '采购',
 '按关键字、状态和下单日期查询采购订单', 'PURCHASE_ORDER_LIST',
 '[{"key":"keyword","label":"关键字","type":"STRING","required":false},{"key":"status","label":"状态","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 2, 1),
(7120, 1, 'INVENTORY_STOCK_LIST', '库存余额', '库存',
 '按产品/仓库关键字查询当前库存余额', 'INVENTORY_STOCK_LIST',
 '[{"key":"keyword","label":"产品/仓库","type":"STRING","required":false}]',
 'report:query', 3, 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1150, 1, 1000, 'system_reports', '报表中心', 'C', '/system/reports',
 'view.report_center', NULL, 'report:query', 'carbon:chart-line', 9, 1, 1, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1150 FROM `sys_role` r WHERE r.`id` IN (1, 2);
