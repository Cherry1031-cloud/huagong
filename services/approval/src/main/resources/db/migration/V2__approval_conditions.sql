-- Condition branches and countersign metadata for the approval service.

ALTER TABLE `appr_definition`
    ADD COLUMN `min_amount` DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `biz_type`;

ALTER TABLE `appr_definition_step`
    ADD COLUMN `approval_mode` VARCHAR(10) NOT NULL DEFAULT 'ANY' AFTER `approver_ref`,
    ADD COLUMN `condition_operator` VARCHAR(20) NOT NULL DEFAULT 'ALWAYS' AFTER `approval_mode`,
    ADD COLUMN `condition_amount` DECIMAL(18,2) NULL AFTER `condition_operator`,
    ADD COLUMN `condition_expression` VARCHAR(500) NULL AFTER `condition_amount`;

ALTER TABLE `appr_instance`
    ADD COLUMN `amount` DECIMAL(18,2) NULL AFTER `title`,
    ADD COLUMN `payload` TEXT NULL AFTER `amount`;
