-- Open-platform API keys are platform-managed. Disable any keys that were
-- created inside tenant workspaces before the console became platform-only.

UPDATE `sys_api_key`
SET `status` = 0
WHERE `tenant_id` <> 1;
