-- M0 seed data.
-- Development credentials: admin / Admin@123 (BCrypt, cost 10).

INSERT INTO `sys_dept` (`id`, `tenant_id`, `parent_id`, `name`, `code`, `leader`, `sort`, `status`) VALUES
(100, 1, 0,   '总经办', 'HQ',       '管理员', 1, 1),
(101, 1, 100, '销售部', 'SALES',    '销售经理', 2, 1),
(102, 1, 100, '采购部', 'PURCHASE', '采购经理', 3, 1),
(103, 1, 100, '仓储部', 'STOCK',    '库管',     4, 1),
(104, 1, 100, '财务部', 'FINANCE',  '会计',     5, 1),
(105, 1, 100, '人资部', 'HR',       '人事',     6, 1);

INSERT INTO `sys_post` (`id`, `tenant_id`, `code`, `name`, `sort`, `status`) VALUES
(200, 1, 'GM',           '总经理',   1, 1),
(201, 1, 'SALES_MGR',    '销售经理', 2, 1),
(202, 1, 'SALES_REP',    '销售代表', 3, 1),
(203, 1, 'PURCHASE_MGR', '采购经理', 4, 1),
(204, 1, 'STOCK_KEEPER', '库管',     5, 1),
(205, 1, 'ACCOUNTANT',   '会计',     6, 1),
(206, 1, 'HR',           '人事',     7, 1);

INSERT INTO `sys_role` (`id`, `tenant_id`, `code`, `name`, `data_scope`, `sort`, `status`, `remark`) VALUES
(1, 1, 'R_SUPER',         '超级管理员', 'ALL',            1, 1, '拥有全部权限'),
(2, 1, 'R_ADMIN',         '管理员',     'ALL',            2, 1, '平台管理员'),
(3, 1, 'R_SALES_MANAGER', '销售经理',   'DEPT_AND_CHILD', 3, 1, '查看本部门及下级数据'),
(4, 1, 'R_SALES',         '销售代表',   'SELF',           4, 1, '仅查看本人数据'),
(5, 1, 'R_PURCHASE',      '采购',       'DEPT',           5, 1, '查看本部门数据'),
(6, 1, 'R_STOCK',         '库管',       'DEPT',           6, 1, '查看本部门数据'),
(7, 1, 'R_FINANCE',       '财务',       'ALL',            7, 1, '查看全部财务数据');

INSERT INTO `sys_user` (`id`, `tenant_id`, `username`, `password_hash`, `real_name`, `phone`, `dept_id`, `post_id`, `status`) VALUES
(1000, 1, 'admin',     '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS', '系统管理员', '13800000000', 100, 200, 1),
(1001, 1, 'sales_mgr', '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS', '销售经理',   '13800000001', 101, 201, 1),
(1002, 1, 'sales01',   '$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS', '销售代表',   '13800000002', 101, 202, 1);

INSERT INTO `sys_user_role` (`tenant_id`, `user_id`, `role_id`) VALUES
(1, 1000, 1),
(1, 1001, 3),
(1, 1002, 4);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(1000, 1, 0,    'system',             '系统管理', 'M', '/system',       'layout.base',       NULL, NULL,                  'carbon:settings',           1, 1, 1, 0, 1),
(1100, 1, 1000, 'system_user',        '用户管理', 'C', '/system/user',  'view.manage_user',  NULL, 'system:user:query',   'ic:round-manage-accounts',  1, 1, 1, 0, 1),
(1200, 1, 1100, 'system_user_query',  '查询',     'F', '',              '',                  NULL, 'system:user:query',   NULL, 1, 0, 0, 0, 1),
(1201, 1, 1100, 'system_user_create', '新增',     'F', '',              '',                  NULL, 'system:user:create',  NULL, 2, 0, 0, 0, 1),
(1202, 1, 1100, 'system_user_update', '修改',     'F', '',              '',                  NULL, 'system:user:update',  NULL, 3, 0, 0, 0, 1),
(1203, 1, 1100, 'system_user_delete', '删除',     'F', '',              '',                  NULL, 'system:user:delete',  NULL, 4, 0, 0, 0, 1),
(1101, 1, 1000, 'system_role',        '角色管理', 'C', '/system/role',  'view.manage_role',  NULL, 'system:role:query',   'carbon:user-role',          2, 1, 1, 0, 1),
(1210, 1, 1101, 'system_role_query',  '查询',     'F', '',              '',                  NULL, 'system:role:query',   NULL, 1, 0, 0, 0, 1),
(1211, 1, 1101, 'system_role_create', '新增',     'F', '',              '',                  NULL, 'system:role:create',  NULL, 2, 0, 0, 0, 1),
(1212, 1, 1101, 'system_role_update', '修改',     'F', '',              '',                  NULL, 'system:role:update',  NULL, 3, 0, 0, 0, 1),
(1213, 1, 1101, 'system_role_delete', '删除',     'F', '',              '',                  NULL, 'system:role:delete',  NULL, 4, 0, 0, 0, 1),
(1102, 1, 1000, 'system_menu',        '菜单管理', 'C', '/system/menu',  'view.manage_menu',  NULL, 'system:menu:query',   'carbon:menu',               3, 1, 1, 0, 1),
(1220, 1, 1102, 'system_menu_query',  '查询',     'F', '',              '',                  NULL, 'system:menu:query',   NULL, 1, 0, 0, 0, 1),
(1221, 1, 1102, 'system_menu_create', '新增',     'F', '',              '',                  NULL, 'system:menu:create',  NULL, 2, 0, 0, 0, 1),
(1222, 1, 1102, 'system_menu_update', '修改',     'F', '',              '',                  NULL, 'system:menu:update',  NULL, 3, 0, 0, 0, 1),
(1223, 1, 1102, 'system_menu_delete', '删除',     'F', '',              '',                  NULL, 'system:menu:delete',  NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id` FROM `sys_role` r CROSS JOIN `sys_menu` m WHERE r.`id` IN (1, 2);

INSERT INTO `sys_dict_type` (`id`, `tenant_id`, `type`, `name`, `status`, `remark`) VALUES
(300, 1, 'sys_user_status',     '用户状态',   1, NULL),
(301, 1, 'sys_data_scope',      '数据范围',   1, NULL),
(302, 1, 'customer_type',       '客户类型',   1, 'M1'),
(303, 1, 'customer_level',      '客户等级',   1, 'M1'),
(304, 1, 'customer_source',     '客户来源',   1, 'M1'),
(305, 1, 'contract_status',     '合同状态',   1, 'M1'),
(306, 1, 'payment_plan_status', '收款计划状态', 1, 'M1'),
(307, 1, 'yes_no',              '是否',       1, NULL);

INSERT INTO `sys_dict_item` (`id`, `tenant_id`, `type`, `label`, `value`, `sort`, `color`, `status`) VALUES
(400, 1, 'sys_user_status', '正常', '1', 1, 'success', 1),
(401, 1, 'sys_user_status', '停用', '0', 2, 'error',   1),
(410, 1, 'sys_data_scope', '全部',         'ALL',            1, NULL, 1),
(411, 1, 'sys_data_scope', '本部门',       'DEPT',           2, NULL, 1),
(412, 1, 'sys_data_scope', '本部门及下级', 'DEPT_AND_CHILD', 3, NULL, 1),
(413, 1, 'sys_data_scope', '本人',         'SELF',           4, NULL, 1),
(414, 1, 'sys_data_scope', '自定义',       'CUSTOM',         5, NULL, 1),
(420, 1, 'customer_type', '单位', 'COMPANY', 1, NULL, 1),
(421, 1, 'customer_type', '个人', 'PERSON',  2, NULL, 1),
(430, 1, 'customer_level', '重点', 'A', 1, 'error',   1),
(431, 1, 'customer_level', '普通', 'B', 2, 'warning', 1),
(432, 1, 'customer_level', '潜在', 'C', 3, 'default', 1),
(440, 1, 'customer_source', '电话',   'PHONE',    1, NULL, 1),
(441, 1, 'customer_source', '拜访',   'VISIT',    2, NULL, 1),
(442, 1, 'customer_source', '转介绍', 'REFERRAL', 3, NULL, 1),
(443, 1, 'customer_source', '网络',   'WEB',      4, NULL, 1),
(444, 1, 'customer_source', '其他',   'OTHER',    5, NULL, 1),
(450, 1, 'contract_status', '草稿',     'DRAFT',     1, 'default', 1),
(451, 1, 'contract_status', '待生效',   'PENDING',   2, 'warning', 1),
(452, 1, 'contract_status', '生效执行', 'ACTIVE',    3, 'success', 1),
(453, 1, 'contract_status', '已完成',   'COMPLETED', 4, 'info',    1),
(454, 1, 'contract_status', '已关闭',   'CLOSED',    5, 'error',   1),
(460, 1, 'payment_plan_status', '待收款',   'PENDING', 1, 'default', 1),
(461, 1, 'payment_plan_status', '部分收款', 'PARTIAL', 2, 'warning', 1),
(462, 1, 'payment_plan_status', '已收款',   'PAID',    3, 'success', 1),
(463, 1, 'payment_plan_status', '已逾期',   'OVERDUE', 4, 'error',   1),
(470, 1, 'yes_no', '是', 'Y', 1, NULL, 1),
(471, 1, 'yes_no', '否', 'N', 2, NULL, 1);

INSERT INTO `sys_config` (`id`, `tenant_id`, `config_key`, `config_value`, `remark`) VALUES
(500, 1, 'system.name',              '华工 ERP', '系统名称'),
(501, 1, 'system.captcha.enabled',   'false',    '登录验证码开关'),
(502, 1, 'system.session.timeout',   '120',      '会话超时（分钟）');

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(600, 1, 'CUSTOMER', '客户编号', 'KH', 'yyyyMMdd', 4, 'DAILY', 0, '', 1),
(601, 1, 'CONTRACT', '合同编号', 'HT', 'yyyyMMdd', 4, 'DAILY', 0, '', 1),
(602, 1, 'RECEIPT',  '收款编号', 'SK', 'yyyyMMdd', 4, 'DAILY', 0, '', 1),
(603, 1, 'PAYMENT',  '付款编号', 'FK', 'yyyyMMdd', 4, 'DAILY', 0, '', 1),
(604, 1, 'INVOICE',  '发票编号', 'FP', 'yyyyMMdd', 4, 'DAILY', 0, '', 1);
