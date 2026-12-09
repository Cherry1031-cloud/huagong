INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1157, 1, 1000, 'manage_recycle', '回收站', 'C', '/manage/recycle',
 'view.manage_recycle', NULL, 'system:recycle:query', 'carbon:trash-can', 20, 1, 1, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1157 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP');
