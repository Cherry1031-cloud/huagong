-- Expense-sourced payables have no supplier.

ALTER TABLE `fin_payable`
    MODIFY COLUMN `supplier_id` BIGINT NULL;
