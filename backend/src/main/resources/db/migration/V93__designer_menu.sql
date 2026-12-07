-- Designer pages: custom fields and print templates.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1140, 1, 1000, 'system_custom_fields', '自定义字段', 'C',
 '/system/custom-fields', 'view.manage_custom-field', NULL,
 'system:custom-field:manage', 'carbon:data-structured', 10, 1, 0, 0, 1),
(1141, 1, 1000, 'system_print_templates', '打印模板', 'C',
 '/system/print-templates', 'view.manage_print-template', NULL,
 'system:print-template:manage', 'carbon:printer', 11, 1, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` = 1 AND m.`id` IN (1140, 1141);
