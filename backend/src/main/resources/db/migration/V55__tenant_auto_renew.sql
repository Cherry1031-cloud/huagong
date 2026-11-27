-- Auto-renewal flag and dunning timestamp.

ALTER TABLE `sys_tenant`
    ADD COLUMN `auto_renew` TINYINT NOT NULL DEFAULT 0 AFTER `domain`;

ALTER TABLE `sys_tenant_bill`
    ADD COLUMN `notified_at` DATETIME NULL AFTER `paid_at`;
