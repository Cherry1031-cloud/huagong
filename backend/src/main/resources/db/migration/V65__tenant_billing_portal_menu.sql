-- Tenant self-service billing portal: visible to each tenant's super administrator.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(9500, 1, 0, 'billing_my', '账单中心', 'C', '/billing/my', 'layout.base$view.billing_my', NULL, 'billing:self:query', 'carbon:receipt', 98, 1, 1, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`) VALUES (1, 1, 9500);
