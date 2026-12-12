-- Home is the landing page and must be visible to every role, including
-- roles created after the original V3 seed.

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`deleted_at` IS NULL
WHERE m.`route_name` = 'home'
  AND m.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM `sys_role_menu` rm
      WHERE rm.`tenant_id` = r.`tenant_id`
        AND rm.`role_id` = r.`id`
        AND rm.`menu_id` = m.`id`
  );
