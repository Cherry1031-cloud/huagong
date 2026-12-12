-- The role menu tree only submits fully-checked nodes. A role that was granted
-- a button but not its page/menu lost the parent route and its query
-- permission. Backfill the parent chain; two passes cover M -> C -> F.

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT DISTINCT rm.`tenant_id`, rm.`role_id`, p.`id`
FROM `sys_role_menu` rm
JOIN `sys_menu` c ON c.`id` = rm.`menu_id` AND c.`deleted_at` IS NULL
JOIN `sys_menu` p ON p.`id` = c.`parent_id` AND p.`tenant_id` = c.`tenant_id`
WHERE c.`parent_id` <> 0
  AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM `sys_role_menu` x
      WHERE x.`tenant_id` = rm.`tenant_id`
        AND x.`role_id` = rm.`role_id`
        AND x.`menu_id` = p.`id`
  );

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT DISTINCT rm.`tenant_id`, rm.`role_id`, p.`id`
FROM `sys_role_menu` rm
JOIN `sys_menu` c ON c.`id` = rm.`menu_id` AND c.`deleted_at` IS NULL
JOIN `sys_menu` p ON p.`id` = c.`parent_id` AND p.`tenant_id` = c.`tenant_id`
WHERE c.`parent_id` <> 0
  AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM `sys_role_menu` x
      WHERE x.`tenant_id` = rm.`tenant_id`
        AND x.`role_id` = rm.`role_id`
        AND x.`menu_id` = p.`id`
  );
