ALTER TABLE `sys_tenant`
    ADD COLUMN `deleted_at` DATETIME(3) NULL AFTER `updated_at`;

CREATE INDEX `idx_tenant_deleted` ON `sys_tenant` (`deleted_at`);
