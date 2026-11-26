-- Personal center: hidden route available to every role, plus home for all roles.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(998, 1, 0, 'user-center', '个人中心', 'C', '/user-center', 'layout.base$view.user-center', NULL, NULL, 'carbon:user-profile', 99, 0, 1, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE m.`id` IN (998, 999);
