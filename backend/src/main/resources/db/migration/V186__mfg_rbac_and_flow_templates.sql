-- Manufacturing BOM management permission separation, optional approval flow templates,
-- and payroll payment ledger support.

-- 1) BOM write/activate permission split from read-only query --------------------
INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `title`, `route_name`, `type`, `permission`, `path`, `component`, `sort`, `status`, `visible`, `keep_alive`, `constant`)
SELECT UUID_SHORT(), p.`tenant_id`, p.`id`, 'BOM维护', 'manufacturing_bom_manage', 'F', 'mfg:bom:manage', '', '', 15, 1, 1, 0, 0
FROM `sys_menu` p
WHERE p.`route_name` = 'manufacturing_bom' AND p.`type` = 'C' AND p.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `permission` FROM `sys_menu` WHERE `deleted_at` IS NULL) x
      WHERE x.`tenant_id` = p.`tenant_id` AND x.`permission` = 'mfg:bom:manage'
  );

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id` AND r.`code` IN ('R_SUPER', 'R_ADMIN') AND r.`deleted_at` IS NULL
WHERE m.`permission` = 'mfg:bom:manage' AND m.`deleted_at` IS NULL;

-- 2) Optional approval flow templates (enabled = 0 by default so existing business
--    rules stay unchanged until admin enables them in Approval Flow page) --------
INSERT INTO `sys_approval_flow` (`id`, `tenant_id`, `biz_type`, `name`, `min_amount`, `enabled`, `remark`)
SELECT UUID_SHORT(), t.`id`, f.`biz_type`, f.`name`, 0, 0, f.`remark`
FROM `sys_tenant` t
CROSS JOIN (
    SELECT 'PURCHASE_ORDER' AS `biz_type`, '采购订单审批模板（默认关闭）' AS `name`, '启用后采购订单确认需老板审批' AS `remark`
    UNION ALL SELECT 'PURCHASE_RETURN', '采购退货审批模板（默认关闭）', '启用后采购退货确认需老板审批'
    UNION ALL SELECT 'PAYABLE_PAYMENT', '采购付款审批模板（默认关闭）', '启用后应付付款需老板审批通过才打款过账'
    UNION ALL SELECT 'RECEIVABLE_RECEIVE', '销售收款审批模板（默认关闭）', '启用后应收收款需老板审批通过才核销入账'
    UNION ALL SELECT 'QUOTATION', '报价单审批模板（默认关闭）', '启用后报价提交需老板审批通过后发送客户'
    UNION ALL SELECT 'CONTRACT_DISCOUNT', '合同折扣审批模板（默认关闭）', '启用后带折扣合同需折扣审批'
    UNION ALL SELECT 'STOCKTAKE', '库存盘点审批模板（默认关闭）', '启用后盘点差异调整需老板审批'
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
WHERE fl.`enabled` = 0 AND fl.`deleted_at` IS NULL
  AND fl.`biz_type` IN ('PURCHASE_ORDER', 'PURCHASE_RETURN', 'PAYABLE_PAYMENT', 'RECEIVABLE_RECEIVE',
                        'QUOTATION', 'CONTRACT_DISCOUNT', 'STOCKTAKE')
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `flow_id`, `step_no` FROM `sys_approval_flow_step`) x
      WHERE x.`tenant_id` = fl.`tenant_id` AND x.`flow_id` = fl.`id` AND x.`step_no` = 1
  );

-- 3) Payroll paid timestamp for ledger and audit --------------------------------
ALTER TABLE `hr_payroll` ADD COLUMN `paid_at` datetime(3) NULL DEFAULT NULL AFTER `status`;
