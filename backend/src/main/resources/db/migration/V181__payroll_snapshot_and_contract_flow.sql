-- Payroll late-deduction rule snapshot:
-- the rule used when generating a payroll is stored on the payroll row, so later
-- changes to the attendance group rule do not rewrite existing payrolls.

ALTER TABLE `hr_payroll`
    ADD COLUMN `late_deduct_mode` VARCHAR(20) NULL COMMENT 'NONE/PER_TIME/PER_MINUTE 规则快照' AFTER `late_deduction`,
    ADD COLUMN `late_deduct_amount` DECIMAL(12,2) NULL COMMENT '扣款金额快照' AFTER `late_deduct_mode`,
    ADD COLUMN `late_deduct_free_count` INT NULL COMMENT '每月免扣次数快照' AFTER `late_deduct_amount`,
    ADD COLUMN `late_deduct_cap` DECIMAL(12,2) NULL COMMENT '每月封顶快照' AFTER `late_deduct_free_count`,
    ADD COLUMN `late_count_snapshot` INT NULL COMMENT '生成时迟到次数' AFTER `late_deduct_cap`,
    ADD COLUMN `late_minutes_snapshot` INT NULL COMMENT '生成时迟到分钟' AFTER `late_count_snapshot`;

-- Approval center menu + buttons for sales roles (so sales can handle approvals when assigned as approver).
INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT m.`tenant_id`, r.`id`, m.`id`
FROM `sys_menu` m
JOIN `sys_role` r ON r.`tenant_id` = m.`tenant_id`
WHERE m.`route_name` IN ('approval', 'approval_center', 'approval_query', 'approval_approve',
                         'approval_reject', 'mobile_approvals')
  AND r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_SALES_MANAGER', 'R_SALES');

-- Default contract submission approval flow: submit goes to the boss (R_SUPER) for approval.
INSERT INTO `sys_approval_flow`
(`id`, `tenant_id`, `biz_type`, `name`, `min_amount`, `enabled`, `remark`)
SELECT UUID_SHORT(), t.`id`, 'CONTRACT', '合同提交审批', 0, 1, '销售提交合同后由老板审批生效'
FROM `sys_tenant` t
WHERE t.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `biz_type` FROM `sys_approval_flow`) x
                  WHERE x.`tenant_id` = t.`id` AND x.`biz_type` = 'CONTRACT');

INSERT INTO `sys_approval_flow_step`
(`id`, `tenant_id`, `flow_id`, `step_no`, `role_code`, `approval_mode`, `condition_operator`, `condition_amount`)
SELECT UUID_SHORT(), f.`tenant_id`, f.`id`, 1, 'R_SUPER', 'ANY', 'ALWAYS', 0
FROM `sys_approval_flow` f
WHERE f.`biz_type` = 'CONTRACT' AND f.`deleted_at` IS NULL
  AND NOT EXISTS (SELECT 1 FROM (SELECT `tenant_id`, `flow_id`, `step_no` FROM `sys_approval_flow_step`) x
                  WHERE x.`tenant_id` = f.`tenant_id` AND x.`flow_id` = f.`id` AND x.`step_no` = 1);
