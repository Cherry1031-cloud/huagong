-- Role/menu corrections:
-- 1) Sales roles must not operate purchase or inventory (boss only); keep product read for 业绩上报.
-- 2) Lead menus/buttons were super-admin only and missing button permissions.
-- 3) Admin role was missing employee archive page/buttons.

-- 1) Revoke purchase/inventory permissions from sales roles
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE r.`code` IN ('R_SALES', 'R_SALES_MANAGER')
  AND (m.`permission` LIKE 'pur:%' OR m.`permission` LIKE 'inv:%'
       OR m.`route_name` IN ('purchase', 'inventory'));

-- Keep read-only product query for sales (used by 业绩上报 product picker)
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` = 'inv_product_query'
  AND r.`code` IN ('R_SALES', 'R_SALES_MANAGER');

-- 2) Lead button menus
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'crm_lead_create', '新增', 'F', '', '', NULL,
       'crm:lead:create', NULL, 2, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'crm_lead' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'crm_lead_create');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'crm_lead_update', '修改', 'F', '', '', NULL,
       'crm:lead:update', NULL, 3, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'crm_lead' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'crm_lead_update');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'crm_lead_delete', '删除', 'F', '', '', NULL,
       'crm:lead:delete', NULL, 4, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'crm_lead' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'crm_lead_delete');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'crm_lead_convert', '转客户', 'F', '', '', NULL,
       'crm:lead:convert', NULL, 5, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'crm_lead' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'crm_lead_convert');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` IN ('crm_lead', 'crm_lead_create', 'crm_lead_update', 'crm_lead_delete', 'crm_lead_convert')
  AND r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_SALES_MANAGER', 'R_SALES');

-- 3) Employee archive button menus + grant to admin/group
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'performance_employee_create', '新增', 'F', '', '', NULL,
       'hr:employee:create', NULL, 2, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'performance_employee' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'performance_employee_create');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'performance_employee_update', '修改', 'F', '', '', NULL,
       'hr:employee:update', NULL, 3, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'performance_employee' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'performance_employee_update');

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'performance_employee_delete', '删除', 'F', '', '', NULL,
       'hr:employee:delete', NULL, 4, 0, 0, 0, 1
FROM `sys_menu` p
WHERE p.`route_name` = 'performance_employee' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = 'performance_employee_delete');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` IN ('performance_employee', 'performance_employee_create',
                         'performance_employee_update', 'performance_employee_delete')
  AND r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP');
