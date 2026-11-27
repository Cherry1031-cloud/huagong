-- Menu, dictionary and audit-log administration belong to the platform team.
-- Tenant workspaces keep user, role and department management only.

UPDATE `sys_menu`
SET `platform_only` = 1
WHERE `route_name` LIKE 'system_menu%'
   OR `route_name` LIKE 'system_dict%'
   OR `route_name` LIKE 'system_audit%';

DELETE rm FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`platform_only` = 1 AND m.`tenant_id` <> 1;

DELETE FROM `sys_menu`
WHERE `platform_only` = 1 AND `tenant_id` <> 1;

-- Older tenant clones can have an empty icon column. Copy the platform icon
-- for the same menu, and guarantee the inventory module icon is present.
UPDATE `sys_menu` m
JOIN `sys_menu` p
  ON p.`tenant_id` = 1
 AND p.`route_name` = m.`route_name`
 AND p.`type` = m.`type`
SET m.`icon` = p.`icon`
WHERE m.`tenant_id` <> 1
  AND (m.`icon` IS NULL OR m.`icon` = '')
  AND p.`icon` IS NOT NULL
  AND p.`icon` <> '';

UPDATE `sys_menu`
SET `icon` = 'carbon:warehouse'
WHERE `tenant_id` = 1
  AND `route_name` = 'inventory'
  AND (`icon` IS NULL OR `icon` = '');
