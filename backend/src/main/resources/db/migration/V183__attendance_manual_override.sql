-- Admin manual attendance status override protection:
-- when manual_override = 1, automatic daily settlement / payroll backfill keeps
-- the admin-adjusted row instead of overwriting it from clock rules.

ALTER TABLE `hr_attendance_day`
    ADD COLUMN `manual_override` INT NOT NULL DEFAULT 0 COMMENT '管理员手工调整标记：1 时自动重算保留';
