-- Enable real Session Management and Permission Templates (backends implemented),
-- remove the unimplemented outbound approval-callback menu to prevent 404 pages,
-- and add quality_status to inventory batches for QC quarantine/hold isolation.

-- 1) Enable and align online session & permission template routes ---------------
UPDATE `sys_menu`
SET `route_name` = 'manage_session', `path` = '/manage/session', `component` = 'view.manage_session',
    `title` = '在线用户', `status` = 1
WHERE `id` = 1130;

UPDATE `sys_menu` SET `status` = 1 WHERE `id` = 1260;

UPDATE `sys_menu`
SET `route_name` = 'manage_permission-template', `path` = '/manage/permission-template',
    `component` = 'view.manage_permission-template', `title` = '权限模板', `status` = 1
WHERE `id` = 1131;

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`code` IN ('R_SUPER', 'R_ADMIN') AND r.`deleted_at` IS NULL
WHERE m.`id` IN (1130, 1260, 1131) AND m.`deleted_at` IS NULL;

-- 2) Remove speculative outbound approval-callback menu without backend queue ----
DELETE FROM `sys_role_menu` WHERE `menu_id` IN (1152, 1262);
DELETE FROM `sys_menu` WHERE `id` IN (1152, 1262);

-- 3) Batch quality status for QC hold/release/reject isolation -------------------
ALTER TABLE `inv_stock_batch`
    ADD COLUMN `quality_status` varchar(20) NOT NULL DEFAULT 'RELEASED' AFTER `quantity`;
