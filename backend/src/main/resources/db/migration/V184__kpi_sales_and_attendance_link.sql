-- Performance linkage fixes:
-- 1) sales_only flag so non-sales staff are not penalized by sales-result KPI metrics (remaining weights normalize).
-- 2) Default PERFORMANCE approval flow to boss (R_SUPER) so 提交审批 does not fail out of the box.
-- 3) Open 绩效考核 menu to all roles so employees can view their own KPI score (backend enforces data scope on summaries).

ALTER TABLE `hr_performance_metric`
    ADD COLUMN `sales_only` INT NOT NULL DEFAULT 0 COMMENT '1 表示仅销售业绩岗参与考核，非销售岗自动跳过并归一化权重';

UPDATE `hr_performance_metric`
SET `sales_only` = 1
WHERE `code` IN ('CONTRACT_COUNT', 'CONTRACT_AMOUNT', 'RECEIPT_AMOUNT', 'COMMISSION_AMOUNT');

INSERT INTO `sys_approval_flow` (`id`, `tenant_id`, `biz_type`, `name`, `min_amount`, `enabled`, `remark`)
SELECT UUID_SHORT(), t.`id`, 'PERFORMANCE', '绩效考核审批', 0, 1, '员工绩效考核由老板审批确认'
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `biz_type` FROM `sys_approval_flow`) x
      WHERE x.`tenant_id` = t.`id` AND x.`biz_type` = 'PERFORMANCE'
  );

INSERT INTO `sys_approval_flow_step`
(`id`, `tenant_id`, `flow_id`, `step_no`, `role_code`, `approval_mode`, `condition_operator`, `condition_amount`)
SELECT UUID_SHORT(), fl.`tenant_id`, fl.`id`, 1, 'R_SUPER', 'ANY', 'ALWAYS', 0
FROM `sys_approval_flow` fl
WHERE fl.`biz_type` = 'PERFORMANCE' AND fl.`deleted_at` IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT `tenant_id`, `flow_id`, `step_no` FROM `sys_approval_flow_step`) x
      WHERE x.`tenant_id` = fl.`tenant_id` AND x.`flow_id` = fl.`id` AND x.`step_no` = 1
  );

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` = 'performance_kpi' AND m.`deleted_at` IS NULL
  AND r.`deleted_at` IS NULL AND r.`status` = 1;
