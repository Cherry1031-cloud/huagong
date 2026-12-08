-- BaseEntity writes updated_at and version on every insert/update.

ALTER TABLE `sys_attachment`
    ADD COLUMN `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) AFTER `created_at`,
    ADD COLUMN `version` INT NOT NULL DEFAULT 0 AFTER `deleted_at`;
