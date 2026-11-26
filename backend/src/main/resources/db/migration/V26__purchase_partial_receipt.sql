-- M13-01 partial purchase receipts.

ALTER TABLE `pur_order_item`
    ADD COLUMN `received_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `quantity`;
