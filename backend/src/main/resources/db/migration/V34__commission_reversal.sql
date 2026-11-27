-- M16-02 commission reversal for sales returns.

ALTER TABLE `fin_commission`
    ADD COLUMN `original_amount` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `amount`,
    ADD COLUMN `reversed_amount` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `original_amount`;

UPDATE `fin_commission`
SET `original_amount` = `amount`
WHERE `original_amount` = 0;
