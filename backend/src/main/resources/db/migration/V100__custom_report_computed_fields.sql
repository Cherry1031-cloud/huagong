-- Computed columns for user-defined reports.

ALTER TABLE `sys_custom_report`
    ADD COLUMN `computed_fields_json` TEXT NULL AFTER `filters_json`;
