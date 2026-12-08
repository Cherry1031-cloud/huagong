-- Group viewer role: sees every company in its tenant without platform rights.

INSERT INTO `sys_role`
(`id`, `tenant_id`, `code`, `name`, `data_scope`, `sort`, `status`, `remark`)
SELECT UUID_SHORT(), t.`id`, 'R_GROUP', '集团管理员', 'ALL', 90, 1,
       '可查看本租户全部公司'
FROM `sys_tenant` t
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_role` r
    WHERE r.`tenant_id` = t.`id` AND r.`code` = 'R_GROUP'
);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT rg.`tenant_id`, rg.`id`, rm.`menu_id`
FROM `sys_role` rg
JOIN `sys_role` rs ON rs.`tenant_id` = rg.`tenant_id` AND rs.`code` = 'R_SUPER'
JOIN `sys_role_menu` rm ON rm.`tenant_id` = rs.`tenant_id` AND rm.`role_id` = rs.`id`
WHERE rg.`code` = 'R_GROUP';
