-- Per-step amount conditions for approval flow branching.

ALTER TABLE `sys_approval_flow_step`
    ADD COLUMN `condition_operator` VARCHAR(20) NOT NULL DEFAULT 'ALWAYS' AFTER `role_code`,
    ADD COLUMN `condition_amount` DECIMAL(18,2) NULL AFTER `condition_operator`;
