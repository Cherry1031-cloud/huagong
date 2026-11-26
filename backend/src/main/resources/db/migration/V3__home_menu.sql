-- Home page as a dynamic route, so the root redirect "/home" is always valid.
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(999, 1, 0, 'home', '首页', 'C', '/home', 'view.home', NULL, NULL, 'material-symbols:home-outline', 0, 1, 1, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 999 FROM `sys_role` r WHERE r.`id` IN (1, 2);
