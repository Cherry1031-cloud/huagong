-- Annual cumulative withholding needs special additional deductions per month.

ALTER TABLE `hr_payroll`
    ADD COLUMN `special_deduction` DECIMAL(18,2) NOT NULL DEFAULT 0.00 AFTER `housing_fund`;
