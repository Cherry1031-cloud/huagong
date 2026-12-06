-- Online session page (served by identity; menu visible to R_SUPER only).

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1130, 1, 1000, 'system_sessions', '在线用户', 'C', '/system/sessions',
 'view.manage_session', NULL, 'system:session:query', 'carbon:user-online', 7, 1, 0, 0, 1),
(1260, 1, 1130, 'system_session_kick', '踢下线', 'F', '', '', NULL,
 'system:session:kick', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` = 1 AND m.`id` IN (1130, 1260);
