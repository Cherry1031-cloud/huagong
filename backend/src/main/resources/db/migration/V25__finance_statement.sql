-- M8-03 customer/supplier statements.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6400, 1, 6000, 'finance_statement', '对账单', 'C', '/finance/statement', 'view.finance_statement', NULL, 'fin:statement:query', 'carbon:document', 4, 1, 1, 0, 1),
(6410, 1, 6400, 'finance_statement_query', '查询', 'F', '', '', NULL, 'fin:statement:query', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6400, 6410);
