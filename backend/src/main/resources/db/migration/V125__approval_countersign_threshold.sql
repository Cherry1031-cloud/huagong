-- Countersign thresholds: any/all/ratio/count.

ALTER TABLE `sys_approval_flow_step`
    ADD COLUMN `approval_ratio` DECIMAL(5,2) NULL AFTER `approval_mode`,
    ADD COLUMN `approval_count` INT NULL AFTER `approval_ratio`;

ALTER TABLE `sys_approval_task`
    ADD COLUMN `required_approvals` INT NOT NULL DEFAULT 1 AFTER `approval_mode`;
