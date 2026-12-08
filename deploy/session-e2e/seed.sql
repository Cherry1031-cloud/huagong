-- E2E-only seed for the online-session tests. Disposable data, never production.
-- Password for both users: Admin@123 (same development bcrypt hash as the platform seed).
SET NAMES utf8mb4;

INSERT INTO `sys_tenant` (`id`, `code`, `name`, `status`, `isolation_mode`)
VALUES (2, 'tenant2', 'E2E 租户', 1, 'SHARED')
ON DUPLICATE KEY UPDATE `code` = VALUES(`code`), `name` = VALUES(`name`), `status` = 1;

INSERT INTO `sys_role` (`id`, `tenant_id`, `code`, `name`, `data_scope`, `sort`, `status`)
VALUES
(20, 2, 'R_SUPER', '租户管理员', 'ALL', 1, 1),
(21, 2, 'R_SALES', '销售代表', 'SELF', 2, 1),
(22, 2, 'R_GROUP', '集团管理员', 'ALL', 90, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 2, 22, `menu_id` FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `role_id` = 20;

INSERT INTO `sys_user` (`id`, `tenant_id`, `username`, `password_hash`, `real_name`, `status`)
VALUES
(3002, 2, 'tenant_admin',
 '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS', '租户管理员', 1),
(3003, 2, 'plain_user',
 '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS', '普通员工', 1)
ON DUPLICATE KEY UPDATE `password_hash` = VALUES(`password_hash`), `status` = 1;

INSERT IGNORE INTO `sys_user_role` (`tenant_id`, `user_id`, `role_id`)
VALUES (2, 3002, 20), (2, 3003, 21);

-- tenant_admin also belongs to R_SALES so countersign (ALL) has two members.
INSERT IGNORE INTO `sys_user_role` (`tenant_id`, `user_id`, `role_id`)
VALUES (2, 3002, 21);

-- Menus are tenant-scoped by the MyBatis tenant interceptor, so tenant2 needs
-- its own rows (new ids) rather than only role grants.
-- 9600-9603 are reserved for this seed and do not collide with platform menus.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2
  AND `menu_id` IN (9001, 9130, 9260);
DELETE FROM `sys_menu` WHERE `tenant_id` = 2
  AND `id` IN (9001, 9130, 9260);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9600, 2, 0, 'home', '首页', 'C', '/home', 'layout.base$view.home', NULL, NULL,
 'material-symbols:home-outline', 0, 1, 1, 0, 1, 0),
(9601, 2, 0, 'system', '系统管理', 'M', '/system', 'layout.base', NULL, NULL,
 'carbon:settings', 1, 1, 1, 0, 1, 0),
(9602, 2, 9601, 'system_sessions', '在线用户', 'C', '/system/sessions',
 'view.manage_session', NULL, 'system:session:query', 'carbon:user-online',
 7, 1, 0, 0, 1, 0),
(9603, 2, 9602, 'system_session_kick', '踢下线', 'F', '', '', NULL,
 'system:session:kick', NULL, 1, 0, 0, 0, 1, 0),
(9604, 2, 9601, 'system_permission_templates', '权限模板', 'C',
 '/system/permission-templates', 'view.manage_permission-template', NULL,
 'system:permission-template:manage', 'carbon:user-role', 8, 1, 0, 0, 1, 0),
(9605, 2, 9601, 'system_role', '角色管理', 'C', '/system/role',
 'view.manage_role', NULL, 'system:role:query', 'carbon:user-role', 2, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9600), (2, 20, 9601), (2, 20, 9602), (2, 20, 9603),
       (2, 20, 9604), (2, 20, 9605), (2, 21, 9600);

INSERT INTO `sys_role` (`id`, `tenant_id`, `code`, `name`, `data_scope`, `sort`, `status`)
VALUES (22, 2, 'R_TPL', 'E2E权限角色', 'SELF', 3, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

INSERT INTO `sys_role` (`id`, `tenant_id`, `code`, `name`, `data_scope`, `sort`, `status`)
VALUES (23, 1, 'R_TPL_PLATFORM', 'E2E平台角色', 'SELF', 3, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

INSERT INTO `sys_role` (`id`, `tenant_id`, `code`, `name`, `data_scope`, `sort`, `status`)
VALUES (24, 1, 'R_E2E_FIXED', 'E2E固定角色', 'SELF', 4, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

-- Company + mobile menu for tenant2 so COMPANY/MOBILE template items can be
-- exercised end to end. 9610/9611 are reserved for this seed.
INSERT INTO `sys_company` (`id`, `tenant_id`, `code`, `name`, `sort`, `status`, `is_default`)
VALUES (9701, 2, 'e2e_company_a', 'E2E甲公司', 1, 1, 1),
       (9702, 2, 'e2e_company_b', 'E2E乙公司', 2, 1, 0)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` IN (9610, 9611);
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` IN (9610, 9611);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9610, 2, 0, 'mobile', '移动端', 'M', '/m', 'layout.blank', NULL, NULL,
 'carbon:mobile', 99, 0, 1, 0, 1, 0),
(9611, 2, 9610, 'mobile_approvals', '待办审批', 'C', '/m/approvals',
 'view.mobile_approvals', NULL, NULL, NULL, 1, 0, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9610), (2, 20, 9611);

-- Designer pages for tenant2. 9620/9621 are reserved for this seed.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` IN (9620, 9621);
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` IN (9620, 9621);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9620, 2, 9601, 'system_custom_fields', '自定义字段', 'C', '/system/custom-fields',
 'view.manage_custom-field', NULL, 'system:custom-field:manage',
 'carbon:data-structured', 10, 1, 0, 0, 1, 0),
(9621, 2, 9601, 'system_print_templates', '打印模板', 'C', '/system/print-templates',
 'view.manage_print-template', NULL, 'system:print-template:manage',
 'carbon:printer', 11, 1, 0, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9620), (2, 20, 9621);

-- Customer page for the custom-field form test. 9630 is reserved for this seed.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` = 9630;
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` = 9630;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9630, 2, 0, 'crm_customer', '客户列表', 'C', '/crm/customer', 'view.crm_customer',
 NULL, 'crm:customer:query', 'carbon:list', 20, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9630);

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`,
 `reset_cycle`, `current_seq`, `current_period`, `status`)
VALUES (9710, 2, 'CUSTOMER', '客户编号', 'KH', 'yyyyMMdd', 4, 'DAILY', 0, '', 1),
       (9711, 2, 'SUPPLIER', '供应商编号', 'GYS', '', 4, 'NEVER', 0, '', 1),
       (9712, 2, 'PRODUCT', '产品编号', 'CP', '', 5, 'NEVER', 0, '', 1),
       (9713, 2, 'PURCHASE_ORDER', '采购订单编号', 'CG', '', 6, 'NEVER', 0, '', 1)
ON DUPLICATE KEY UPDATE `status` = 1;

-- Approval flow designer menu for tenant2. 9640 is reserved for this seed.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` = 9640;
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` = 9640;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9640, 2, 0, 'approval_flow', '审批流程', 'C', '/approval/flow', 'view.approval_flow',
 NULL, 'approval:flow:query', 'carbon:flow', 30, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9640);

-- Approval center for the approval-service E2E. 9641 is reserved for this seed.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` = 9641;
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` = 9641;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9641, 2, 0, 'approval_center', '审批中心', 'C', '/approval/center',
 'view.approval_center', NULL, 'approval:query', 'carbon:task-approved', 34, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9641);

-- Callback operations page for the approval-service E2E.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` = 9690;
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` = 9690;
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9690, 2, 0, 'system_approval_callbacks', '审批回调', 'C',
 '/system/approval-callbacks', 'view.approval_callbacks', NULL,
 'approval:callback:manage', 'carbon:notification', 35, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9690);

-- Approval callback operations page + one FAILED callback for replay E2E.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` = 9680;
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` = 9680;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9680, 2, 9601, 'system_approval_callbacks', '审批回调', 'C',
 '/system/approval-callbacks', 'view.approval_callbacks', NULL,
 'approval:callback:manage', 'carbon:notification', 14, 1, 0, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9680);

-- Contract / purchase pages for custom-field and template printing E2E.
-- 9650/9660 are menus, 9801 is a minimal DRAFT contract row.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` IN (9650, 9660);
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` IN (9650, 9660);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9650, 2, 0, 'sales_contract', '合同列表', 'C', '/sales/contract', 'view.sales_contract',
 NULL, 'sal:contract:query', 'carbon:document-tasks', 31, 1, 1, 0, 1, 0),
(9660, 2, 0, 'purchase_order', '采购订单', 'C', '/purchase/order', 'view.purchase_order',
 NULL, 'pur:order:query', 'carbon:document', 32, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9650), (2, 20, 9660);

-- Inventory/payroll pages and sample rows for template-print E2E.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` IN (9680, 9681);
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` IN (9680, 9681);
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9680, 2, 0, 'inventory_stockin', '入库单', 'C', '/inventory/stockin',
 'view.inventory_stockin', NULL, 'stock:in:query', 'carbon:archive', 40, 1, 1, 0, 1, 0),
(9681, 2, 0, 'performance_payroll', '工资单', 'C', '/performance/payroll',
 'view.performance_payroll', NULL, 'fin:payroll:query', 'carbon:badge', 41, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9680), (2, 20, 9681);

DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` = 9691;
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` = 9691;
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9691, 2, 0, 'inventory_trace', '批次追溯', 'C', '/inventory/trace',
 'view.inventory_trace', NULL, 'inv:batch:query', 'carbon:flow', 42, 1, 1, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9691);

INSERT INTO `inv_warehouse` (`id`, `tenant_id`, `code`, `name`, `status`)
VALUES (9730, 2, 'E2E-WH', 'E2E 仓库', 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

INSERT INTO `inv_stock_in`
(`id`, `tenant_id`, `code`, `warehouse_id`, `biz_date`, `status`,
 `total_quantity`, `total_amount`, `remark`)
VALUES (9732, 2, 'E2E-SIN-001', 9730, '2026-12-08', 'DRAFT', 2, 20, 'E2E 入库单')
ON DUPLICATE KEY UPDATE `remark` = VALUES(`remark`), `status` = 'DRAFT';

INSERT INTO `hr_payroll`
(`id`, `tenant_id`, `period`, `user_id`, `base_salary`, `commission_amount`,
 `bonus_amount`, `deduction_amount`, `net_amount`, `status`, `remark`)
VALUES (9733, 2, '2026-12', 3002, 10000, 0, 0, 0, 10000, 'DRAFT', 'E2E 工资条')
ON DUPLICATE KEY UPDATE `net_amount` = VALUES(`net_amount`), `remark` = VALUES(`remark`);

-- Template printing for inventory documents and payslips (tenant2).
DELETE FROM `sys_print_template`
 WHERE `tenant_id` = 2 AND `biz_type` IN
       ('STOCK_IN', 'STOCK_OUT', 'TRANSFER', 'STOCKTAKE', 'PAYROLL');

INSERT INTO `sys_print_template`
(`id`, `tenant_id`, `biz_type`, `code`, `name`, `content`, `status`)
VALUES
(9720, 2, 'STOCK_IN', 'E2E_STOCK_IN', '入库单模板',
 '<h2>入库单</h2><p>单号：{{code}}</p><p>仓库：{{warehouseName}}</p><p>日期：{{bizDate}}</p><p>数量：{{totalQuantity}}</p><p>金额：{{totalAmount}}</p><p>备注：{{remark}}</p>', 1),
(9721, 2, 'STOCK_OUT', 'E2E_STOCK_OUT', '出库单模板',
 '<h2>出库单</h2><p>单号：{{code}}</p><p>仓库：{{warehouseName}}</p><p>日期：{{bizDate}}</p><p>数量：{{totalQuantity}}</p><p>金额：{{totalAmount}}</p>', 1),
(9722, 2, 'TRANSFER', 'E2E_TRANSFER', '调拨单模板',
 '<h2>调拨单</h2><p>单号：{{code}}</p><p>{{fromWarehouseName}} → {{toWarehouseName}}</p><p>数量：{{totalQuantity}}</p>', 1),
(9723, 2, 'STOCKTAKE', 'E2E_STOCKTAKE', '盘点单模板',
 '<h2>盘点单</h2><p>单号：{{code}}</p><p>仓库：{{warehouseName}}</p><p>实盘：{{totalQuantity}}</p><p>差异：{{diffQuantity}}</p>', 1),
(9724, 2, 'PAYROLL', 'E2E_PAYROLL', '工资条模板',
 '<h2>工资条</h2><p>月份：{{period}}</p><p>员工：{{employee}}</p><p>应发：{{grossAmount}}</p><p>实发：{{netAmount}}</p>', 1)
ON DUPLICATE KEY UPDATE `content` = VALUES(`content`), `status` = 1;

INSERT INTO `sal_contract`
(`id`, `tenant_id`, `code`, `customer_id`, `title`, `type`, `status`, `sign_date`,
 `currency`, `tax_rate`, `amount_excl_tax`, `tax_amount`, `amount_incl_tax`,
 `total_amount`, `cost_amount`, `gross_profit`)
VALUES (9801, 2, 'E2E-CT-001', 0, 'E2E模板打印合同', 'PRODUCT', 'DRAFT', '2026-12-07',
 'CNY', 0, 100000.0000, 28000.0000, 128000.0000, 128000.0000, 0, 128000.0000)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 'DRAFT';

-- Extra contracts so the chart can aggregate more rows than one table page.
INSERT INTO `sal_contract`
(`id`, `tenant_id`, `code`, `customer_id`, `title`, `type`, `status`, `sign_date`,
 `currency`, `tax_rate`, `amount_excl_tax`, `tax_amount`, `amount_incl_tax`,
 `total_amount`, `cost_amount`, `gross_profit`)
VALUES
(9831, 2, 'E2E-RPT-001', 0, 'E2E汇总合同01', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9832, 2, 'E2E-RPT-002', 0, 'E2E汇总合同02', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9833, 2, 'E2E-RPT-003', 0, 'E2E汇总合同03', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9834, 2, 'E2E-RPT-004', 0, 'E2E汇总合同04', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9835, 2, 'E2E-RPT-005', 0, 'E2E汇总合同05', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9836, 2, 'E2E-RPT-006', 0, 'E2E汇总合同06', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9837, 2, 'E2E-RPT-007', 0, 'E2E汇总合同07', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9838, 2, 'E2E-RPT-008', 0, 'E2E汇总合同08', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9839, 2, 'E2E-RPT-009', 0, 'E2E汇总合同09', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9840, 2, 'E2E-RPT-010', 0, 'E2E汇总合同10', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9841, 2, 'E2E-RPT-011', 0, 'E2E汇总合同11', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9842, 2, 'E2E-RPT-012', 0, 'E2E汇总合同12', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9843, 2, 'E2E-RPT-013', 0, 'E2E汇总合同13', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9844, 2, 'E2E-RPT-014', 0, 'E2E汇总合同14', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9845, 2, 'E2E-RPT-015', 0, 'E2E汇总合同15', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9846, 2, 'E2E-RPT-016', 0, 'E2E汇总合同16', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9847, 2, 'E2E-RPT-017', 0, 'E2E汇总合同17', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9848, 2, 'E2E-RPT-018', 0, 'E2E汇总合同18', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9849, 2, 'E2E-RPT-019', 0, 'E2E汇总合同19', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9850, 2, 'E2E-RPT-020', 0, 'E2E汇总合同20', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9851, 2, 'E2E-RPT-021', 0, 'E2E汇总合同21', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9852, 2, 'E2E-RPT-022', 0, 'E2E汇总合同22', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9853, 2, 'E2E-RPT-023', 0, 'E2E汇总合同23', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000),
(9854, 2, 'E2E-RPT-024', 0, 'E2E汇总合同24', 'PRODUCT', 'DRAFT', '2026-12-07', 'CNY', 0, 1000.0000, 0, 1000.0000, 1000.0000, 0, 1000.0000)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 'DRAFT';

-- Payment plans for E2E-CT-001 so the contract -> receivable join has rows.
INSERT INTO `sal_payment_plan`
(`id`, `tenant_id`, `contract_id`, `seq`, `plan_date`, `ratio`, `amount`,
 `received_amount`, `status`)
VALUES
(9861, 2, 9801, 1, '2026-12-01', 0.5, 100.0000, 40.0000, 'PARTIAL'),
(9862, 2, 9801, 2, '2027-01-01', 0.5, 60.0000, 60.0000, 'PAID')
ON DUPLICATE KEY UPDATE `amount` = VALUES(`amount`),
 `received_amount` = VALUES(`received_amount`), `status` = VALUES(`status`);

-- Report center: tenant2 needs its own report definitions and menus.
DELETE FROM `sys_role_menu` WHERE `tenant_id` = 2 AND `menu_id` IN (9670, 9671, 9672);
DELETE FROM `sys_menu` WHERE `tenant_id` = 2 AND `id` IN (9670, 9671, 9672);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`,
 `status`, `platform_only`)
VALUES
(9670, 2, 9601, 'system_reports', '报表中心', 'C', '/system/reports', 'view.report_center',
 NULL, 'report:query', 'carbon:chart-line', 12, 1, 1, 0, 1, 0),
(9671, 2, 9601, 'system_custom_reports', '自定义报表', 'C', '/system/reports/custom',
 'view.report_custom', NULL, 'report:query', 'carbon:data-table', 13, 1, 0, 0, 1, 0),
(9672, 2, 9671, 'report_design_manage', '设计报表', 'F', '', '', NULL,
 'report:design:manage', NULL, 1, 0, 0, 0, 1, 0)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`), `status` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 9670), (2, 20, 9671), (2, 20, 9672);

INSERT INTO `sys_report_definition`
(`id`, `tenant_id`, `code`, `name`, `category`, `description`, `handler_key`,
 `param_schema`, `permission`, `sort`, `status`) VALUES
(9901, 2, 'SALES_CONTRACT_LIST', '销售合同明细', '销售',
 '按关键字、状态和签约日期查询合同金额明细', 'SALES_CONTRACT_LIST',
 '[{"key":"keyword","label":"关键字","type":"STRING","required":false},{"key":"status","label":"状态","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 1, 1),
(9902, 2, 'PURCHASE_ORDER_LIST', '采购订单明细', '采购',
 '按关键字、状态和下单日期查询采购订单', 'PURCHASE_ORDER_LIST',
 '[{"key":"keyword","label":"关键字","type":"STRING","required":false},{"key":"status","label":"状态","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 2, 1),
(9903, 2, 'INVENTORY_STOCK_LIST', '库存余额', '库存',
 '按产品/仓库关键字查询当前库存余额', 'INVENTORY_STOCK_LIST',
 '[{"key":"keyword","label":"产品/仓库","type":"STRING","required":false}]',
 'report:query', 3, 1),
(9904, 2, 'SALES_CUSTOMER_SUMMARY', '客户销售汇总', '销售',
 '按客户汇总合同数与合同金额', 'SALES_CUSTOMER_SUMMARY',
 '[{"key":"keyword","label":"客户","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 4, 1),
(9905, 2, 'SALES_MONTHLY_TREND', '销售月度趋势', '销售',
 '按签约月份汇总合同数、客户数与合同金额', 'SALES_MONTHLY_TREND',
 '[{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 5, 1),
(9906, 2, 'PURCHASE_SUPPLIER_SUMMARY', '供应商采购汇总', '采购',
 '按供应商汇总采购单数、数量与金额', 'PURCHASE_SUPPLIER_SUMMARY',
 '[{"key":"keyword","label":"供应商","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 4, 1),
(9907, 2, 'INVENTORY_WAREHOUSE_SUMMARY', '仓库库存汇总', '库存',
 '按仓库汇总产品数、库存数量与采购成本价值', 'INVENTORY_WAREHOUSE_SUMMARY',
 '[{"key":"keyword","label":"仓库编码/名称","type":"STRING","required":false}]',
 'report:query', 4, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

