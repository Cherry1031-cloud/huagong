-- Controlled optional join for user-defined reports.

ALTER TABLE `sys_custom_report`
    ADD COLUMN `join_key` VARCHAR(50) NULL AFTER `source_key`;
