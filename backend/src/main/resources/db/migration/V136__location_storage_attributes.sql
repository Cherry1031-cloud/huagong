-- Storage attributes for locations and products: temperature zone and isolation.

ALTER TABLE `inv_location`
    ADD COLUMN `temperature_zone` VARCHAR(20) NOT NULL DEFAULT 'NORMAL' AFTER `warehouse_id`,
    ADD COLUMN `isolation_type` VARCHAR(20) NOT NULL DEFAULT 'NONE' AFTER `temperature_zone`;

ALTER TABLE `inv_product`
    ADD COLUMN `storage_zone` VARCHAR(20) NULL AFTER `barcode`,
    ADD COLUMN `hazard_flag` TINYINT NOT NULL DEFAULT 0 AFTER `storage_zone`;
