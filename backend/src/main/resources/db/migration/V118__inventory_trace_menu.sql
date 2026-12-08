-- Batch traceability page.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1153, 1, 4000, 'inventory_trace', '批次追溯', 'C', '/inventory/trace',
 'view.inventory_trace', NULL, 'inv:batch:query', 'carbon:flow', 10, 1, 1, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1153 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_INVENTORY');
