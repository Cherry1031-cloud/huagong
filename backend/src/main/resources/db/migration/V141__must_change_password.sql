-- First login / admin reset forces a password change.

ALTER TABLE `sys_user`
    ADD COLUMN `must_change_password` TINYINT NOT NULL DEFAULT 0 AFTER `password_hash`;
