-- Payables are generated from purchase invoices only. A purchase order may
-- have several partial invoices, so the unique key must move from the order
-- id to the invoice id. The old receipt-based payable path is removed.

ALTER TABLE `fin_payable`
    DROP INDEX `uk_payable_order`;

ALTER TABLE `fin_payable`
    ADD KEY `idx_payable_order` (`tenant_id`, `purchase_order_id`);

ALTER TABLE `fin_payable`
    DROP INDEX `idx_payable_invoice`;

ALTER TABLE `fin_payable`
    ADD UNIQUE KEY `uk_payable_invoice` (`tenant_id`, `invoice_id`);
