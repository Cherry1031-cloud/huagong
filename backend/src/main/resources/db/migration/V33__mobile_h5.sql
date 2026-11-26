-- M17-01 mobile H5 workbench (hidden from desktop menu).

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(9000, 1, 0,    'mobile',              '移动端',   'M', '/m',                'layout.blank',            '/m/home', NULL,                    'carbon:mobile', 99, 0, 1, 0, 1),
(9100, 1, 9000, 'mobile_home',         '移动工作台', 'C', '/m/home',           'view.mobile_home',        NULL,      NULL,                    NULL,             1, 0, 1, 0, 1),
(9200, 1, 9000, 'mobile_approvals',    '待办审批', 'C', '/m/approvals',      'view.mobile_approvals',   NULL,      'approval:query',         NULL,             2, 0, 1, 0, 1),
(9300, 1, 9000, 'mobile_followups',    '客户跟进', 'C', '/m/followups',      'view.mobile_followups',   NULL,      'crm:followup:query',     NULL,             3, 0, 1, 0, 1),
(9400, 1, 9000, 'mobile_receivables',  '应收催收', 'C', '/m/receivables',    'view.mobile_receivables', NULL,      'fin:receivable:query',   NULL,             4, 0, 1, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4, 5, 6, 7)
  AND m.`id` IN (9000, 9100, 9200, 9300, 9400);
