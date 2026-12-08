-- Notifications can be addressed to a single user. Rows with user_id NULL
-- stay tenant-wide (for example low-stock warnings).

ALTER TABLE `sys_notification`
    DROP INDEX `uk_notification_type_biz`;

ALTER TABLE `sys_notification`
    ADD UNIQUE KEY `uk_notification_user_biz` (`tenant_id`, `type`, `biz_id`, `user_id`);

ALTER TABLE `sys_notification`
    ADD KEY `idx_notification_user` (`tenant_id`, `user_id`, `read_flag`, `created_at`);
