-- Tenants may require every user to enroll TOTP before using business APIs.

ALTER TABLE `sys_tenant`
    ADD COLUMN `require_mfa` TINYINT NOT NULL DEFAULT 0 AFTER `auto_renew`;
