-- Attribute each receipt to the employee and time that recorded it, so the
-- boss work log can show collections per employee per day.

ALTER TABLE `sal_receipt_record`
    ADD COLUMN `received_by` BIGINT NULL AFTER `amount`,
    ADD COLUMN `received_at` DATETIME(3) NULL AFTER `received_by`;

ALTER TABLE `sal_receipt_record`
    ADD KEY `idx_receipt_day` (`tenant_id`, `received_by`, `received_at`);
