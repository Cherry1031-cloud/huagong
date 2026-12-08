-- Tenant administrators can manage the companies of their own tenant.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), t.`id`, 1000, 'system_company', '公司管理', 'C',
       '/system/company', 'view.system_company', NULL,
       'system:company:query', 'carbon:enterprise', 10, 1, 1, 0, 1
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), m.`tenant_id`, m.`id`, 'system_company_query', '查询', 'F',
       '', '', NULL, 'system:company:query', NULL, 1, 0, 0, 0, 1
FROM `sys_menu` m WHERE m.`route_name` = 'system_company';

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), m.`tenant_id`, m.`id`, 'system_company_create', '新增', 'F',
       '', '', NULL, 'system:company:create', NULL, 2, 0, 0, 0, 1
FROM `sys_menu` m WHERE m.`route_name` = 'system_company';

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), m.`tenant_id`, m.`id`, 'system_company_update', '修改', 'F',
       '', '', NULL, 'system:company:update', NULL, 3, 0, 0, 0, 1
FROM `sys_menu` m WHERE m.`route_name` = 'system_company';

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), m.`tenant_id`, m.`id`, 'system_company_delete', '删除', 'F',
       '', '', NULL, 'system:company:delete', NULL, 4, 0, 0, 0, 1
FROM `sys_menu` m WHERE m.`route_name` = 'system_company';

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` IN ('system_company', 'system_company_query',
                         'system_company_create', 'system_company_update',
                         'system_company_delete')
  AND r.`code` IN ('R_SUPER', 'R_ADMIN');
