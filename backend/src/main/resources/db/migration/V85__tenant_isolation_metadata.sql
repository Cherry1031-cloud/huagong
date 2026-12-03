-- Tenant isolation metadata for the microservice/control-plane migration.
-- Existing tenants remain on the shared schema until the schema router is live.

ALTER TABLE `sys_tenant`
    ADD COLUMN `isolation_mode` VARCHAR(20) NOT NULL DEFAULT 'SHARED' AFTER `status`,
    ADD COLUMN `db_name` VARCHAR(64) NULL AFTER `isolation_mode`,
    ADD COLUMN `db_secret_ref` VARCHAR(128) NULL AFTER `db_name`;

UPDATE `sys_tenant` SET `isolation_mode` = 'SHARED' WHERE `isolation_mode` IS NULL OR `isolation_mode` = '';
