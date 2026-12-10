-- Enforce one active employee per system user. A generated column keeps
-- soft-deleted employees out of the unique key without clearing historical
-- user_id values.

ALTER TABLE `hr_employee`
    ADD COLUMN `active_user_id` BIGINT
        GENERATED ALWAYS AS (CASE WHEN `deleted_at` IS NULL THEN `user_id` ELSE NULL END) STORED,
    ADD UNIQUE KEY `uk_employee_active_user` (`tenant_id`, `active_user_id`);
