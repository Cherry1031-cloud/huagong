-- M15-02e income statement and balance sheet.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6990, 1, 6000, 'finance_reports', '财务报表', 'C', '/finance/reports', 'view.finance_reports', NULL, 'fin:report:query', 'carbon:chart-bar', 12, 1, 1, 0, 1),
(6991, 1, 6990, 'finance_report_query', '查询', 'F', '', '', NULL, 'fin:report:query', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6990, 6991);
