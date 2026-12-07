-- Countersign (会签) mode per flow step. ANY keeps the old behaviour: one
-- task for the step and any user holding the role may decide it. ALL creates
-- one task per eligible user; every task must approve before the step passes.

ALTER TABLE `sys_approval_flow_step`
    ADD COLUMN `approval_mode` VARCHAR(10) NOT NULL DEFAULT 'ANY' AFTER `role_code`;

ALTER TABLE `sys_approval_task`
    ADD COLUMN `approval_mode` VARCHAR(10) NOT NULL DEFAULT 'ANY' AFTER `role_code`;
