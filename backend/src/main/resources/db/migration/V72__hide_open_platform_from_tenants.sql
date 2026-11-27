-- The open-platform key console is operated by the platform team only.
-- Tenant users should not see or manage platform API keys.

UPDATE `sys_menu`
SET `platform_only` = 1
WHERE `route_name` LIKE 'system_open_api%';

DELETE rm FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`platform_only` = 1 AND m.`tenant_id` <> 1;

DELETE FROM `sys_menu`
WHERE `platform_only` = 1 AND `tenant_id` <> 1;
