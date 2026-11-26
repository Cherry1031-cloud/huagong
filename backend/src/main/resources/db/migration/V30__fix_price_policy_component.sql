-- Align price policy menu component with the generated frontend route key.

UPDATE `sys_menu`
SET `component` = 'view.sales_price-policy'
WHERE `id` = 3600;
