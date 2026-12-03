-- Platform tenant used as the provisioning template. The password hash below
-- is the repository's development hash for admin / Admin@123.

INSERT INTO sys_tenant (id, code, name, status, isolation_mode)
VALUES (1, 'default', '默认租户', 1, 'SHARED');

INSERT INTO sys_dept (id, tenant_id, parent_id, name, code, leader, sort, status) VALUES
(100, 1, 0,   '总经办', 'HQ',    '管理员', 1, 1),
(101, 1, 100, '销售部', 'SALES', '销售经理', 2, 1);

INSERT INTO sys_post (id, tenant_id, code, name, sort, status) VALUES
(200, 1, 'GM', '总经理', 1, 1);

INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status) VALUES
(1, 1, 'R_SUPER', '超级管理员', 'ALL', 1, 1),
(2, 1, 'R_SALES', '销售代表', 'SELF', 2, 1);

INSERT INTO sys_user
(id, tenant_id, username, password_hash, real_name, dept_id, post_id, status) VALUES
(1000, 1, 'admin',
 '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS',
 '系统管理员', 100, 200, 1);

INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, 1000, 1);

INSERT INTO sys_company
(id, tenant_id, code, name, sort, status, is_default) VALUES
(900, 1, 'default', '默认租户', 0, 1, 1);

INSERT INTO sys_user_company (tenant_id, user_id, company_id) VALUES (1, 1000, 900);

INSERT INTO sys_menu
(id, tenant_id, parent_id, route_name, title, type, path, component, permission,
 sort, visible, keep_alive, constant, status, platform_managed, platform_only) VALUES
(1000, 1, 0,    'dashboard', '工作台', 'M', '/dashboard', '', NULL,
 1, 1, 1, 0, 1, 0, 0),
(1001, 1, 1000, 'sales', '销售管理', 'C', '/sales', 'view.sales', 'sales:query',
 2, 1, 1, 0, 1, 0, 0),
(1002, 1, 1000, 'platform_admin', '平台管理', 'C', '/platform', 'view.platform',
 'system:tenant:query', 3, 1, 1, 0, 1, 1, 1);

INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES
(1, 1, 1000), (1, 1, 1001), (1, 1, 1002);

INSERT INTO sys_dict_type (id, tenant_id, type, name, status) VALUES
(300, 1, 'order_status', '订单状态', 1);

INSERT INTO sys_dict_item (id, tenant_id, type, label, value, sort, status) VALUES
(301, 1, 'order_status', '待处理', 'PENDING', 1, 1);

INSERT INTO sys_config (id, tenant_id, config_key, config_value, remark) VALUES
(500, 1, 'system.name', '华工 ERP', '系统名称');

INSERT INTO sys_number_rule
(id, tenant_id, code, name, prefix, date_pattern, seq_length, reset_cycle, current_seq,
 current_period, status) VALUES
(600, 1, 'CUSTOMER', '客户编号', 'KH', 'yyyyMMdd', 4, 'DAILY', 0, '', 1);

INSERT INTO fin_account
(id, tenant_id, code, name, category, direction, parent_id, level, status) VALUES
(700, 1, '1001', '库存现金', 'ASSET', 'DEBIT', NULL, 1, 1),
(701, 1, '100101', '人民币现金', 'ASSET', 'DEBIT', 700, 2, 1);

INSERT INTO fin_commission_rule
(id, tenant_id, name, min_profit, max_profit, rate, status) VALUES
(800, 1, '默认提成', 0, 100000, 0.0300, 1);
