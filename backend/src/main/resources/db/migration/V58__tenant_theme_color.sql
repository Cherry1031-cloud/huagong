-- White-label primary color applied to the tenant UI.

ALTER TABLE `sys_tenant`
    ADD COLUMN `theme_color` VARCHAR(20) NULL AFTER `logo_url`;
