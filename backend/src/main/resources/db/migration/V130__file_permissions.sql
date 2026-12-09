-- Explicit permissions for the generic file endpoints. Business attachments
-- additionally check the owning module's query/create/update/delete permission.

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1158, 1, 1000, 'system_file_upload', '文件上传', 'F', '', '', NULL,
 'system:file:upload', NULL, 60, 0, 0, 0, 1),
(1159, 1, 1000, 'system_file_download', '文件下载', 'F', '', '', NULL,
 'system:file:download', NULL, 61, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1158 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_SALES_MANAGER', 'R_SALES',
                   'R_PURCHASE', 'R_STOCK', 'R_FINANCE');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1159 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_SALES_MANAGER', 'R_SALES',
                   'R_PURCHASE', 'R_STOCK', 'R_FINANCE');
