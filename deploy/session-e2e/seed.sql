-- E2E-only seed for the online-session tests. Disposable data, never production.
-- Password for both users: Admin@123 (same development bcrypt hash as the platform seed).

INSERT INTO `sys_tenant` (`id`, `code`, `name`, `status`, `isolation_mode`)
VALUES (2, 'tenant2', 'E2E 租户', 1, 'SHARED')
ON DUPLICATE KEY UPDATE `code` = VALUES(`code`), `name` = VALUES(`name`), `status` = 1;

INSERT INTO `sys_role` (`id`, `tenant_id`, `code`, `name`, `data_scope`, `sort`, `status`)
VALUES
(20, 2, 'R_SUPER', '租户管理员', 'ALL', 1, 1),
(21, 2, 'R_SALES', '销售代表', 'SELF', 2, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`), `status` = 1;

INSERT INTO `sys_user` (`id`, `tenant_id`, `username`, `password_hash`, `real_name`, `status`)
VALUES
(3002, 2, 'tenant_admin',
 '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS', '租户管理员', 1),
(3003, 2, 'plain_user',
 '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS', '普通员工', 1)
ON DUPLICATE KEY UPDATE `password_hash` = VALUES(`password_hash`), `status` = 1;

INSERT IGNORE INTO `sys_user_role` (`tenant_id`, `user_id`, `role_id`)
VALUES (2, 3002, 20), (2, 3003, 21);

-- System parent + online-session menu/button for the tenant admin role.
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
VALUES (2, 20, 1000), (2, 20, 1130), (2, 20, 1260);
