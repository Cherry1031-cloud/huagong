-- Serial numbers on transfers and stocktakes.

ALTER TABLE `inv_transfer_item`
    ADD COLUMN `serial_nos` VARCHAR(2000) NULL AFTER `batch_no`;

ALTER TABLE `inv_stocktake_item`
    ADD COLUMN `serial_nos` VARCHAR(2000) NULL AFTER `diff_qty`;

ALTER TABLE `inv_serial_number`
    ADD COLUMN `transfer_id` BIGINT NULL AFTER `stock_out_id`,
    ADD COLUMN `stocktake_id` BIGINT NULL AFTER `transfer_id`;
