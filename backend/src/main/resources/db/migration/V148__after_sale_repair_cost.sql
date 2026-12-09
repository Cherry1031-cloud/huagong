-- After-sale repair labor and parts cost.

ALTER TABLE `sal_after_sale`
    ADD COLUMN `labor_hours` DECIMAL(18,2) NOT NULL DEFAULT 0.00 AFTER `inventory_status`,
    ADD COLUMN `labor_rate` DECIMAL(18,2) NOT NULL DEFAULT 0.00 AFTER `labor_hours`,
    ADD COLUMN `parts_cost` DECIMAL(18,2) NOT NULL DEFAULT 0.00 AFTER `labor_rate`,
    ADD COLUMN `other_cost` DECIMAL(18,2) NOT NULL DEFAULT 0.00 AFTER `parts_cost`,
    ADD COLUMN `repair_cost` DECIMAL(18,2) NOT NULL DEFAULT 0.00 AFTER `other_cost`;
