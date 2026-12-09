-- Batch-level cost tracking alongside moving weighted average.

ALTER TABLE `inv_stock_batch`
    ADD COLUMN `unit_cost` DECIMAL(18,4) NOT NULL DEFAULT 0.0000 AFTER `expiry_date`;
