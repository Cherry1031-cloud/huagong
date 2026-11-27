-- Mobile pages for bosses and employees: profile/payslips, customer lookup,
-- contract lookup and stock lookup. Hidden from the desktop menu tree.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(9450, 1, 9000, 'mobile_me',        '我的',     'C', '/m/me',        'view.mobile_me',        NULL, NULL,                   'carbon:user-avatar',           5, 0, 1, 0, 1),
(9460, 1, 9000, 'mobile_customers', '客户查询', 'C', '/m/customers', 'view.mobile_customers', NULL, 'crm:customer:query',   'carbon:user-multiple',         6, 0, 1, 0, 1),
(9470, 1, 9000, 'mobile_contracts', '合同查询', 'C', '/m/contracts', 'view.mobile_contracts', NULL, 'sal:contract:query',   'carbon:document',              7, 0, 1, 0, 1),
(9480, 1, 9000, 'mobile_stock',     '库存查询', 'C', '/m/stock',     'view.mobile_stock',     NULL, 'inv:stock:query',      'carbon:inventory-management',  8, 0, 1, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 9450 FROM `sys_role` r WHERE r.`tenant_id` = 1;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT DISTINCT 1, rm.`role_id`, 9460
FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = 1
WHERE m.`permission` = 'crm:customer:query';

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT DISTINCT 1, rm.`role_id`, 9470
FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = 1
WHERE m.`permission` = 'sal:contract:query';

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT DISTINCT 1, rm.`role_id`, 9480
FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = 1
WHERE m.`permission` = 'inv:stock:query';
