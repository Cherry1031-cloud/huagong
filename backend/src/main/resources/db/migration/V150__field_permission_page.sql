-- Web page for field-level permission rules.

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1164, 1, 1000, 'system_fieldpermission', '字段权限设置', 'C', '/system/field-permission',
 'view.system_fieldpermission', NULL, 'system:field:permission', 'carbon:view', 66, 1, 1, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1164 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN');
