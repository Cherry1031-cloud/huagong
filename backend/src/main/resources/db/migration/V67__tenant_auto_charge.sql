-- Automatic charging for tenants that opt in. The provider customer id is an
-- opaque reference to a mandate/token stored by the payment provider.

ALTER TABLE `sys_tenant`
    ADD COLUMN `auto_charge` TINYINT NOT NULL DEFAULT 0 AFTER `auto_renew`,
    ADD COLUMN `payment_customer_id` VARCHAR(128) NULL AFTER `auto_charge`;

ALTER TABLE `sys_tenant_payment_order`
    ADD COLUMN `auto_charge` TINYINT NOT NULL DEFAULT 0 AFTER `status`,
    ADD COLUMN `attempts` INT NOT NULL DEFAULT 0 AFTER `auto_charge`,
    ADD COLUMN `next_attempt_at` DATETIME NULL AFTER `attempts`,
    ADD COLUMN `last_error` VARCHAR(500) NULL AFTER `next_attempt_at`,
    ADD KEY `idx_payment_auto` (`tenant_id`, `status`, `auto_charge`, `next_attempt_at`);
