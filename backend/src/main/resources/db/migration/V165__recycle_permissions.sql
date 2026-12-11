-- Granular permissions for recycle-bin restore and permanent purge.
-- Previously the endpoints were reachable by any authenticated user.

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1165, 1, 1157, 'system_recycle_restore', '回收站恢复', 'F', '', '', NULL,
 'system:recycle:restore', NULL, 1, 0, 0, 0, 1),
(1166, 1, 1157, 'system_recycle_purge', '回收站彻底删除', 'F', '', '', NULL,
 'system:recycle:delete', NULL, 2, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1165 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1166 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP');
