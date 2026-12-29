-- Sales / Inventory / Finance / Report closure fixes:
-- 1) Tighten delivery-confirm and return-confirm permissions; sales can draft, boss/admin confirms returns.
-- 2) Split product price ledger permission from full report center; hide report center from plain sales.
-- 3) Declare per-report business permission in sys_report_definition.permission (enforced in ReportService).
-- 4) Seed optional SALES_RETURN approval flow template (disabled by default so direct boss confirm still works).
-- 5) Create sal_refund table for refunds owed to customers who already paid, plus pay permission.
-- 6) Rename generic stock in/out menus to make clear they are non-contract/non-PO other stock movements.

-- 1) Delivery / Return confirm permissions ------------------------------------
-- Plain sales and stock keeper cannot confirm sales outbound; sales manager may confirm (data scope enforced).
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`permission` = 'sal:delivery:confirm'
  AND r.`code` IN ('R_SALES', 'R_STOCK');

-- Return confirmation posts stock-in and receivable reversal: only boss/admin/group roles.
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`permission` = 'sal:return:confirm'
  AND r.`code` NOT IN ('R_SUPER', 'R_ADMIN', 'R_GROUP');

-- 2) Product price ledger gets its own permission code -------------------------
UPDATE `sys_menu` SET `permission` = 'report:price:query'
WHERE `route_name` = 'report_price' AND `deleted_at` IS NULL;

-- Plain sales no longer sees the whole report center or custom report designer menu.
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`route_name` IN ('system_reports', 'system_custom_reports')
  AND r.`code` = 'R_SALES';

-- 3) Business permission per report definition ---------------------------------
UPDATE `sys_report_definition` SET `permission` = 'pur:order:query'
WHERE `code` IN ('PURCHASE_ORDER_LIST', 'PURCHASE_SUPPLIER_SUMMARY') AND `deleted_at` IS NULL;

UPDATE `sys_report_definition` SET `permission` = 'inv:stockin:query'
WHERE `code` = 'INVENTORY_WAREHOUSE_SUMMARY' AND `deleted_at` IS NULL;

UPDATE `sys_report_definition` SET `permission` = 'inv:product:query'
WHERE `code` = 'INVENTORY_STOCK_LIST' AND `deleted_at` IS NULL;

UPDATE `sys_report_definition` SET `permission` = 'report:query'
WHERE `code` IN ('SALES_CONTRACT_LIST', 'SALES_CUSTOMER_SUMMARY', 'SALES_MONTHLY_TREND') AND `deleted_at` IS NULL;

-- 4) Optional SALES_RETURN approval flow template (disabled by default) --------
INSERT INTO `sys_approval_flow` (`id`, `tenant_id`, `biz_type`, `name`, `min_amount`, `enabled`, `remark`)
SELECT UUID_SHORT(), t.`id`, 'SALES_RETURN', '销售退货审批', 0, 0,
       '默认关闭（退货确认权限仅老板/管理员）。开启后退货单确认需老板审批通过才回库冲账'
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `biz_type` FROM `sys_approval_flow`) x
      WHERE x.`tenant_id` = t.`id` AND x.`biz_type` = 'SALES_RETURN'
  );

INSERT INTO `sys_approval_flow_step`
(`id`, `tenant_id`, `flow_id`, `step_no`, `role_code`, `approval_mode`, `condition_operator`, `condition_amount`)
SELECT UUID_SHORT(), fl.`tenant_id`, fl.`id`, 1, 'R_SUPER', 'ANY', 'ALWAYS', 0
FROM `sys_approval_flow` fl
WHERE fl.`biz_type` = 'SALES_RETURN' AND fl.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `flow_id`, `step_no` FROM `sys_approval_flow_step`) x
      WHERE x.`tenant_id` = fl.`tenant_id` AND x.`flow_id` = fl.`id` AND x.`step_no` = 1
  );

-- 5) Customer refund payable table ---------------------------------------------
CREATE TABLE IF NOT EXISTS `sal_refund` (
    `id`            BIGINT         NOT NULL,
    `tenant_id`     BIGINT         NOT NULL DEFAULT 1,
    `code`          VARCHAR(50)    NOT NULL,
    `return_id`     BIGINT         NOT NULL,
    `contract_id`   BIGINT         NULL,
    `customer_id`   BIGINT         NOT NULL,
    `amount`        DECIMAL(18,4)  NOT NULL DEFAULT 0.0000,
    `status`        VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    `refunded_at`   DATETIME(3)    NULL,
    `refunded_by`   BIGINT         NULL,
    `remark`        VARCHAR(500)   NULL,
    `created_at`    DATETIME(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)    NULL,
    `version`       INT            NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sal_refund_return` (`tenant_id`, `return_id`, `deleted_at`),
    KEY `idx_sal_refund_customer` (`tenant_id`, `customer_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'sales_refund_pay', '退款付款', 'F', '', '', NULL,
       'sal:refund:pay', NULL, 15, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'sales_return' AND p.`type` = 'C' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x
      WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'sales_refund_pay'
  );

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`deleted_at` IS NULL
WHERE m.`route_name` = 'sales_refund_pay' AND m.`deleted_at` IS NULL
  AND r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_FINANCE');

-- 6) Clarify generic stock movement menus ---------------------------------------
UPDATE `sys_menu` SET `title` = '其他入库单' WHERE `route_name` = 'inventory_stockin' AND `deleted_at` IS NULL;
UPDATE `sys_menu` SET `title` = '其他出库单' WHERE `route_name` = 'inventory_stockout' AND `deleted_at` IS NULL;
