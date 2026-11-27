-- Billing contact used by email/SMS dunning.

ALTER TABLE `sys_tenant`
    ADD COLUMN `billing_email` VARCHAR(128) NULL AFTER `domain`,
    ADD COLUMN `billing_phone` VARCHAR(32) NULL AFTER `billing_email`;
