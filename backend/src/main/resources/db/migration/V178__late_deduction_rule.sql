-- Late deduction rules per attendance group + per-day late occurrence count.

ALTER TABLE `hr_attendance_group`
    ADD COLUMN `late_deduct_enabled`    TINYINT(1)    NOT NULL DEFAULT 0 AFTER `early_grace_minutes`,
    ADD COLUMN `late_deduct_mode`       VARCHAR(20)   NOT NULL DEFAULT 'PER_TIME' AFTER `late_deduct_enabled`,
    ADD COLUMN `late_deduct_amount`     DECIMAL(10,2) NOT NULL DEFAULT 0 AFTER `late_deduct_mode`,
    ADD COLUMN `late_deduct_free_count` INT           NOT NULL DEFAULT 0 AFTER `late_deduct_amount`,
    ADD COLUMN `late_deduct_cap`        DECIMAL(10,2) NOT NULL DEFAULT 0 AFTER `late_deduct_free_count`;

ALTER TABLE `hr_attendance_day`
    ADD COLUMN `late_count` INT NOT NULL DEFAULT 0 AFTER `late_minutes`;

ALTER TABLE `hr_attendance`
    ADD COLUMN `late_minutes` INT NOT NULL DEFAULT 0 AFTER `late_count`;

ALTER TABLE `hr_payroll`
    ADD COLUMN `late_deduction` DECIMAL(18,2) NOT NULL DEFAULT 0 AFTER `attendance_deduction`;
