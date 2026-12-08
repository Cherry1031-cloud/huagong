-- Product purchase/sale price ledger, batch level.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), t.`id`, 1000, 'report_price', '产品价格台账', 'C',
       '/report/product-price', 'view.report_price', NULL,
       'report:query', 'carbon:currency', 11, 1, 1, 0, 1
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL;

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` = 'report_price'
  AND r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_SALES_MANAGER', 'R_SALES', 'R_FINANCE');
