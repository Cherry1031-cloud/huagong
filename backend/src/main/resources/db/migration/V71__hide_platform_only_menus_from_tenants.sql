-- Platform tenant administration must never appear in tenant workspaces.

ALTER TABLE `sys_menu`
    ADD COLUMN `platform_only` TINYINT NOT NULL DEFAULT 0 AFTER `platform_managed`;

UPDATE `sys_menu`
SET `platform_only` = 1
WHERE `route_name` IN (
    'system_tenant',
    'system_tenant_query',
    'system_tenant_create',
    'system_tenant_update'
);

DELETE rm FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`platform_only` = 1 AND m.`tenant_id` <> 1;

DELETE FROM `sys_menu`
WHERE `platform_only` = 1 AND `tenant_id` <> 1;
