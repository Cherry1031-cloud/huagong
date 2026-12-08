-- Daily CRM work log: customer intent level plus the work-log page.

ALTER TABLE `crm_customer`
    ADD COLUMN `intent_level` VARCHAR(20) NULL AFTER `level`;

INSERT INTO `sys_dict_type` (`id`, `tenant_id`, `type`, `name`, `status`, `remark`) VALUES
(309, 1, 'customer_intent', '客户意向', 1, 'CRM work log');

INSERT INTO `sys_dict_item` (`id`, `tenant_id`, `type`, `label`, `value`, `sort`, `color`, `status`) VALUES
(490, 1, 'customer_intent', '高意向', 'HIGH',   1, 'error',   1),
(491, 1, 'customer_intent', '中意向', 'MEDIUM', 2, 'warning', 1),
(492, 1, 'customer_intent', '低意向', 'LOW',    3, 'default', 1),
(493, 1, 'customer_intent', '已成交', 'DEAL',   4, 'success', 1),
(494, 1, 'customer_intent', '已流失', 'LOST',   5, 'default', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), t.`id`, 2000, 'crm_worklog', '工作日志', 'C',
       '/crm/work-log', 'view.crm_worklog', NULL,
       'crm:worklog:query', 'carbon:notebook', 3, 1, 1, 0, 1
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), m.`tenant_id`, m.`id`, 'crm_worklog_query', '查询', 'F',
       '', '', NULL, 'crm:worklog:query', NULL, 1, 0, 0, 0, 1
FROM `sys_menu` m
WHERE m.`route_name` = 'crm_worklog';

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` IN ('crm_worklog', 'crm_worklog_query')
  AND r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_SALES_MANAGER', 'R_SALES');
