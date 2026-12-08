-- Operations page for persisted approval decision callbacks.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1152, 1, 1000, 'system_approval_callbacks', '审批回调', 'C',
 '/system/approval-callbacks', 'view.approval_callbacks', NULL,
 'approval:callback:manage', 'carbon:notification', 12, 1, 0, 0, 1),
(1262, 1, 1152, 'approval_callback_retry', '重放回调', 'F', '', '', NULL,
 'approval:callback:manage', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2) AND m.`id` IN (1152, 1262);
