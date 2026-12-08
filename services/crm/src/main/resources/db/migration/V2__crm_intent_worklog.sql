-- Customer intent level used by the daily work log.

ALTER TABLE `crm_customer`
    ADD COLUMN `intent_level` VARCHAR(20) NULL AFTER `level`;
