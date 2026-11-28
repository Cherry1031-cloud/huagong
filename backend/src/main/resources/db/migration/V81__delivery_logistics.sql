ALTER TABLE `sal_delivery`
    ADD COLUMN `logistics_company` VARCHAR(100) NULL AFTER `delivery_date`,
    ADD COLUMN `tracking_no` VARCHAR(100) NULL AFTER `logistics_company`,
    ADD COLUMN `shipped_at` DATETIME(3) NULL AFTER `tracking_no`,
    ADD COLUMN `received_at` DATETIME(3) NULL AFTER `shipped_at`,
    ADD COLUMN `receiver` VARCHAR(100) NULL AFTER `received_at`,
    ADD COLUMN `logistics_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' AFTER `receiver`;
