-- M0-08b system pages: department, dictionary, audit logs.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(1103, 1, 1000, 'system_dept',  '部门管理', 'C', '/system/dept',  'view.manage_dept',  NULL, 'system:dept:query',  'carbon:tree-view',        4, 1, 1, 0, 1),
(1104, 1, 1000, 'system_dict',  '字典管理', 'C', '/system/dict',  'view.manage_dict',  NULL, 'system:dict:query',  'carbon:book',             5, 1, 1, 0, 1),
(1105, 1, 1000, 'system_audit', '审计日志', 'C', '/system/audit', 'view.manage_audit', NULL, 'system:audit:query', 'carbon:document-audit',   6, 1, 1, 0, 1),
(1230, 1, 1103, 'system_dept_create',  '新增部门', 'F', '', '', NULL, 'system:dept:create', NULL, 1, 0, 0, 0, 1),
(1231, 1, 1103, 'system_dept_update',  '修改部门', 'F', '', '', NULL, 'system:dept:update', NULL, 2, 0, 0, 0, 1),
(1232, 1, 1103, 'system_dept_delete',  '删除部门', 'F', '', '', NULL, 'system:dept:delete', NULL, 3, 0, 0, 0, 1),
(1240, 1, 1104, 'system_dict_create',  '新增字典', 'F', '', '', NULL, 'system:dict:create', NULL, 1, 0, 0, 0, 1),
(1241, 1, 1104, 'system_dict_update',  '修改字典', 'F', '', '', NULL, 'system:dict:update', NULL, 2, 0, 0, 0, 1),
(1242, 1, 1104, 'system_dict_delete',  '删除字典', 'F', '', '', NULL, 'system:dict:delete', NULL, 3, 0, 0, 0, 1),
(1250, 1, 1105, 'system_audit_login',  '登录日志查询', 'F', '', '', NULL, 'system:login-log:query', NULL, 1, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2) AND m.`id` IN (1103, 1104, 1105, 1230, 1231, 1232, 1240, 1241, 1242, 1250);
