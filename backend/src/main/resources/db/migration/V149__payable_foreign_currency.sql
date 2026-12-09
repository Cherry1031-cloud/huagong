-- Foreign-currency payables and FX gain/loss on settlement.

ALTER TABLE `fin_payable`
    ADD COLUMN `invoice_id` BIGINT NULL AFTER `expense_id`,
    ADD COLUMN `currency` VARCHAR(10) NOT NULL DEFAULT 'CNY' AFTER `total_amount`,
    ADD COLUMN `exchange_rate` DECIMAL(18,6) NOT NULL DEFAULT 1.000000 AFTER `currency`,
    ADD COLUMN `base_total_amount` DECIMAL(18,4) NOT NULL DEFAULT 0.0000 AFTER `exchange_rate`,
    ADD COLUMN `base_paid_amount` DECIMAL(18,4) NOT NULL DEFAULT 0.0000 AFTER `paid_amount`,
    ADD KEY `idx_payable_invoice` (`tenant_id`, `invoice_id`);

UPDATE `fin_payable`
   SET `base_total_amount` = `total_amount`, `base_paid_amount` = `paid_amount`
 WHERE `base_total_amount` = 0;

ALTER TABLE `fin_payment_record`
    ADD COLUMN `currency` VARCHAR(10) NOT NULL DEFAULT 'CNY' AFTER `amount`,
    ADD COLUMN `exchange_rate` DECIMAL(18,6) NOT NULL DEFAULT 1.000000 AFTER `currency`,
    ADD COLUMN `base_amount` DECIMAL(18,4) NOT NULL DEFAULT 0.0000 AFTER `exchange_rate`,
    ADD COLUMN `ap_amount` DECIMAL(18,4) NOT NULL DEFAULT 0.0000 AFTER `base_amount`,
    ADD COLUMN `fx_gain_loss` DECIMAL(18,4) NOT NULL DEFAULT 0.0000 AFTER `ap_amount`;
