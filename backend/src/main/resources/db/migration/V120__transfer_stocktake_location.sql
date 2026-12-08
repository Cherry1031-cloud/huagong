-- Location binding for transfers and stocktakes.

ALTER TABLE `inv_transfer`
    ADD COLUMN `from_location_id` BIGINT NULL AFTER `from_warehouse_id`,
    ADD COLUMN `to_location_id` BIGINT NULL AFTER `to_warehouse_id`;

ALTER TABLE `inv_stocktake`
    ADD COLUMN `location_id` BIGINT NULL AFTER `warehouse_id`;
