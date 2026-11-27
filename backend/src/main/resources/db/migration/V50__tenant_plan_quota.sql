-- Tenant plan, user quota and branding fields.

ALTER TABLE `sys_tenant`
    ADD COLUMN `plan` VARCHAR(20) NOT NULL DEFAULT 'STANDARD' AFTER `name`,
    ADD COLUMN `max_users` INT NOT NULL DEFAULT 50 AFTER `plan`,
    ADD COLUMN `logo_url` VARCHAR(500) NULL AFTER `max_users`,
    ADD COLUMN `domain` VARCHAR(200) NULL AFTER `logo_url`;
