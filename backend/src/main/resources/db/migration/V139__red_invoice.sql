-- Red (credit) invoices reference the original invoice.

ALTER TABLE `fin_invoice`
    ADD COLUMN `red_of_id` BIGINT NULL AFTER `contract_id`,
    ADD KEY `idx_invoice_red_of` (`tenant_id`, `red_of_id`);
