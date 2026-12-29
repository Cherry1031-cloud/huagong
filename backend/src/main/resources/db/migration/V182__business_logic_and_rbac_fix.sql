-- Business logic and RBAC fixes for normal daily usage:
-- 1) Seed default approval flows for leave, attendance apply and expense so they do not auto-approve silently.
-- 2) Restrict purchase / stock-in to boss roles (keep read-only product query for pickers).
-- 3) Restrict expense payment (bank payout + ledger posting) to finance and boss/admin roles.
-- 4) Backfill missing button permission menus (post, after-sale, location, number-rule) and grant them properly.
-- 5) Ensure every role referenced by an approval flow step has approval center query/act permissions.

-- 1) Default approval flows -> boss (R_SUPER) ---------------------------------
INSERT INTO `sys_approval_flow` (`id`, `tenant_id`, `biz_type`, `name`, `min_amount`, `enabled`, `remark`)
SELECT UUID_SHORT(), t.`id`, f.`biz_type`, f.`name`, 0, 1, f.`remark`
FROM `sys_tenant` t
CROSS JOIN (
    SELECT 'LEAVE_REQUEST' AS `biz_type`, '请假申请审批' AS `name`, '员工请假默认由老板审批' AS `remark`
    UNION ALL SELECT 'ATTENDANCE_APPLY', '考勤申请审批', '补卡/加班/外出/出差默认由老板审批'
    UNION ALL SELECT 'EXPENSE_REIMBURSEMENT', '费用报销审批', '费用报销默认由老板审批'
) f
WHERE t.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `biz_type` FROM `sys_approval_flow`) x
      WHERE x.`tenant_id` = t.`id` AND x.`biz_type` = f.`biz_type`
  );

INSERT INTO `sys_approval_flow_step`
(`id`, `tenant_id`, `flow_id`, `step_no`, `role_code`, `approval_mode`, `condition_operator`, `condition_amount`)
SELECT UUID_SHORT(), fl.`tenant_id`, fl.`id`, 1, 'R_SUPER', 'ANY', 'ALWAYS', 0
FROM `sys_approval_flow` fl
WHERE fl.`biz_type` IN ('LEAVE_REQUEST', 'ATTENDANCE_APPLY', 'EXPENSE_REIMBURSEMENT')
  AND fl.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `flow_id`, `step_no` FROM `sys_approval_flow_step`) x
      WHERE x.`tenant_id` = fl.`tenant_id` AND x.`flow_id` = fl.`id` AND x.`step_no` = 1
  );

-- 2) Purchase & stock-in only for boss/admin roles -----------------------------
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE r.`code` IN ('R_SALES', 'R_SALES_MANAGER', 'R_PURCHASE', 'R_STOCK')
  AND ((m.`permission` LIKE 'pur:%' OR m.`permission` LIKE 'inv:%')
       OR m.`route_name` IN ('purchase', 'inventory'))
  AND NOT (m.`route_name` = 'inv_product_query');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` = 'inv_product_query' AND m.`deleted_at` IS NULL
  AND r.`code` IN ('R_SALES', 'R_SALES_MANAGER', 'R_PURCHASE', 'R_STOCK');

-- 3) Expense payout & legacy payment-plan receive restricted to finance/boss ---
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`permission` = 'fin:expense:pay'
  AND r.`code` NOT IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_FINANCE');

DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE m.`permission` = 'sal:payment:receive'
  AND r.`code` NOT IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_FINANCE');

-- 4) Backfill missing permission menu rows --------------------------------------
-- 4a) Post permissions under system_user (岗位下拉被用户管理和员工档案共用)
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, b.`route_name`, b.`title`, 'F', '', '', NULL,
       b.`permission`, NULL, b.`sort`, 0, 0, 0, 1
FROM `sys_menu` p
CROSS JOIN (
    SELECT 'system_post_query' AS `route_name`, '岗位查询' AS `title`, 'system:post:query' AS `permission`, 1 AS `sort`
    UNION ALL SELECT 'system_post_create', '岗位新增', 'system:post:create', 2
    UNION ALL SELECT 'system_post_update', '岗位修改', 'system:post:update', 3
    UNION ALL SELECT 'system_post_delete', '岗位删除', 'system:post:delete', 4
) b
WHERE p.`route_name` = 'system_user' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x
      WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = b.`route_name`
  );

-- 4b) After-sale buttons under sales_after_sale
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, b.`route_name`, b.`title`, 'F', '', '', NULL,
       b.`permission`, NULL, b.`sort`, 0, 0, 0, 1
FROM `sys_menu` p
CROSS JOIN (
    SELECT 'sales_after_sale_create' AS `route_name`, '新增售后' AS `title`, 'sal:aftersale:create' AS `permission`, 1 AS `sort`
    UNION ALL SELECT 'sales_after_sale_update', '修改售后', 'sal:aftersale:update', 2
    UNION ALL SELECT 'sales_after_sale_delete', '删除售后', 'sal:aftersale:delete', 3
) b
WHERE p.`route_name` = 'sales_after_sale' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x
      WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = b.`route_name`
  );

-- 4c) Location buttons under inventory_location
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, b.`route_name`, b.`title`, 'F', '', '', NULL,
       b.`permission`, NULL, b.`sort`, 0, 0, 0, 1
FROM `sys_menu` p
CROSS JOIN (
    SELECT 'inventory_location_create' AS `route_name`, '新增库位' AS `title`, 'inv:location:create' AS `permission`, 1 AS `sort`
    UNION ALL SELECT 'inventory_location_update', '修改库位', 'inv:location:update', 2
    UNION ALL SELECT 'inventory_location_delete', '删除库位', 'inv:location:delete', 3
) b
WHERE p.`route_name` = 'inventory_location' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x
      WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = b.`route_name`
  );

-- 4d) Number-rule buttons under system directory
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, b.`route_name`, b.`title`, 'F', '', '', NULL,
       b.`permission`, NULL, b.`sort`, 0, 0, 0, 1
FROM `sys_menu` p
CROSS JOIN (
    SELECT 'system_number_rule_query' AS `route_name`, '编号规则查询' AS `title`, 'system:number-rule:query' AS `permission`, 90 AS `sort`
    UNION ALL SELECT 'system_number_rule_create', '编号规则新增', 'system:number-rule:create', 91
    UNION ALL SELECT 'system_number_rule_update', '编号规则修改', 'system:number-rule:update', 92
    UNION ALL SELECT 'system_number_rule_delete', '编号规则删除', 'system:number-rule:delete', 93
) b
WHERE p.`route_name` = 'system' AND p.`type` = 'M' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `route_name` FROM `sys_menu`) x
      WHERE x.`tenant_id` = p.`tenant_id` AND x.`route_name` = b.`route_name`
  );

-- Grants for backfilled buttons:
-- Post query -> every role with user-management or employee-archive page (plus admin roles).
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT r.`tenant_id`, r.`id`, m.`id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`tenant_id` = r.`tenant_id` AND m.`route_name` = 'system_post_query' AND m.`deleted_at` IS NULL
WHERE r.`deleted_at` IS NULL
  AND (r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP')
       OR EXISTS (
           SELECT 1 FROM `sys_role_menu` rm
           JOIN `sys_menu` pm ON pm.`id` = rm.`menu_id` AND pm.`tenant_id` = rm.`tenant_id`
           WHERE rm.`role_id` = r.`id` AND rm.`tenant_id` = r.`tenant_id`
             AND pm.`route_name` IN ('system_user', 'performance_employee') AND pm.`deleted_at` IS NULL
       ));

-- Post write -> roles that can create users (plus admin roles).
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT r.`tenant_id`, r.`id`, m.`id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`tenant_id` = r.`tenant_id`
     AND m.`route_name` IN ('system_post_create', 'system_post_update', 'system_post_delete')
     AND m.`deleted_at` IS NULL
WHERE r.`deleted_at` IS NULL
  AND (r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP')
       OR EXISTS (
           SELECT 1 FROM `sys_role_menu` rm
           JOIN `sys_menu` pm ON pm.`id` = rm.`menu_id` AND pm.`tenant_id` = rm.`tenant_id`
           WHERE rm.`role_id` = r.`id` AND rm.`tenant_id` = r.`tenant_id`
             AND pm.`permission` = 'system:user:create' AND pm.`deleted_at` IS NULL
       ));

-- After-sale buttons -> roles that hold sales_after_sale page (or admin roles).
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT r.`tenant_id`, r.`id`, m.`id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`tenant_id` = r.`tenant_id`
     AND m.`route_name` IN ('sales_after_sale_create', 'sales_after_sale_update', 'sales_after_sale_delete')
     AND m.`deleted_at` IS NULL
WHERE r.`deleted_at` IS NULL
  AND (r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP')
       OR EXISTS (
           SELECT 1 FROM `sys_role_menu` rm
           JOIN `sys_menu` pm ON pm.`id` = rm.`menu_id` AND pm.`tenant_id` = rm.`tenant_id`
           WHERE rm.`role_id` = r.`id` AND rm.`tenant_id` = r.`tenant_id`
             AND pm.`route_name` = 'sales_after_sale' AND pm.`deleted_at` IS NULL
       ));

-- Location buttons -> roles that hold inventory_location page (or admin roles).
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT r.`tenant_id`, r.`id`, m.`id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`tenant_id` = r.`tenant_id`
     AND m.`route_name` IN ('inventory_location_create', 'inventory_location_update', 'inventory_location_delete')
     AND m.`deleted_at` IS NULL
WHERE r.`deleted_at` IS NULL
  AND (r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP')
       OR EXISTS (
           SELECT 1 FROM `sys_role_menu` rm
           JOIN `sys_menu` pm ON pm.`id` = rm.`menu_id` AND pm.`tenant_id` = rm.`tenant_id`
           WHERE rm.`role_id` = r.`id` AND rm.`tenant_id` = r.`tenant_id`
             AND pm.`route_name` = 'inventory_location' AND pm.`deleted_at` IS NULL
       ));

-- Number-rule permissions -> boss / system admin.
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` LIKE 'system_number_rule_%' AND m.`permission` LIKE 'system:number-rule:%'
  AND m.`deleted_at` IS NULL AND r.`deleted_at` IS NULL
  AND r.`code` IN ('R_SUPER', 'R_ADMIN');

-- 5) Every approver role in flow steps can open and act in approval center ------
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT r.`tenant_id`, r.`id`, m.`id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`tenant_id` = r.`tenant_id`
WHERE m.`route_name` IN ('approval', 'approval_center', 'approval_query', 'approval_approve',
                         'approval_reject', 'mobile_approvals')
  AND m.`deleted_at` IS NULL AND r.`deleted_at` IS NULL
  AND EXISTS (
      SELECT 1 FROM `sys_approval_flow_step` s
      JOIN `sys_approval_flow` fl ON fl.`id` = s.`flow_id` AND fl.`tenant_id` = s.`tenant_id`
          AND fl.`deleted_at` IS NULL
      WHERE s.`tenant_id` = r.`tenant_id` AND s.`role_code` = r.`code` AND s.`deleted_at` IS NULL
  );
