-- Permission template page menu (R_SUPER only).

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1131, 1, 1000, 'system_permission_templates', '权限模板', 'C',
 '/system/permission-templates', 'view.manage_permission-template', NULL,
 'system:permission-template:manage', 'carbon:user-role', 8, 1, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1131 FROM `sys_role` r WHERE r.`id` = 1;
