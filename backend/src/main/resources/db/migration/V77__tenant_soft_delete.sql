-- sys_tenant already has deleted_at from the original multi-tenant schema.
-- Add an index so soft-deleted tenants are filtered efficiently.

CREATE INDEX `idx_tenant_deleted` ON `sys_tenant` (`deleted_at`);
