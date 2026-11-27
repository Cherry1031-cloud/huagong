-- Half-day leave + admin leave ledger menu.

ALTER TABLE `hr_leave_request`
    ADD COLUMN `half_day` VARCHAR(2) NULL AFTER `days`;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(7600, 1, 7000, 'performance_leave', '请假台账', 'C', '/performance/leave', 'view.performance_leave', NULL, 'hr:leave:query', 'carbon:calendar', 6, 1, 1, 0, 1),
(7610, 1, 7600, 'performance_leave_query', '查询', 'F', '', '', NULL, 'hr:leave:query', NULL, 1, 0, 0, 0, 1),
(7611, 1, 7600, 'performance_leave_cancel', '撤销', 'F', '', '', NULL, 'hr:leave:cancel', NULL, 2, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7) AND m.`id` IN (7600, 7610, 7611);
