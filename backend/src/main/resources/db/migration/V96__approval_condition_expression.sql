-- Arbitrary scalar-field conditions for approval flow steps.

ALTER TABLE `sys_approval_flow_step`
    ADD COLUMN `condition_expression` VARCHAR(500) NULL AFTER `condition_amount`;
