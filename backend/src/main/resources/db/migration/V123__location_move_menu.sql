-- Location stock operations: upbin / pick / move.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1155, 1, 1154, 'inventory_location_move', '库位操作', 'F', '', '', NULL,
 'inv:location:move', NULL, 1, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1155 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_INVENTORY');
