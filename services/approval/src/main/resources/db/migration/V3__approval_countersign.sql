-- Countersign task fan-out and preassignment.

ALTER TABLE `appr_task`
    ADD COLUMN `approval_mode` VARCHAR(10) NOT NULL DEFAULT 'ANY' AFTER `approver_ref`,
    ADD COLUMN `approver_id` BIGINT NULL AFTER `approval_mode`;

CREATE INDEX `idx_appr_task_approver_id`
    ON `appr_task` (`tenant_id`, `approver_id`, `status`);
