-- Expense reimbursement creates an accounts-payable row on approval.

ALTER TABLE `fin_payable`
    ADD COLUMN `expense_id` BIGINT NULL AFTER `purchase_order_id`,
    ADD KEY `idx_payable_expense` (`tenant_id`, `expense_id`);
