-- Mark menus that originate from the platform so full tenant sync can update
-- or disable them without touching tenant-specific custom menus.

ALTER TABLE `sys_menu`
    ADD COLUMN `platform_managed` TINYINT NOT NULL DEFAULT 0 AFTER `status`;

UPDATE `sys_menu` SET `platform_managed` = 1 WHERE `tenant_id` = 1;

UPDATE `sys_menu` m
    JOIN `sys_menu` p ON p.`tenant_id` = 1 AND p.`route_name` = m.`route_name`
SET m.`platform_managed` = 1
WHERE m.`tenant_id` <> 1;
