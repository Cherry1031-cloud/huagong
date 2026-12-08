-- Menus whose component key did not match the generated frontend imports, so
-- clicking them threw "View component ... not found".

UPDATE `sys_menu` SET `component` = 'view.inventory_product'
WHERE `route_name` = 'inv_product';

UPDATE `sys_menu` SET `component` = 'view.inventory_warehouse'
WHERE `route_name` = 'inv_warehouse';

UPDATE `sys_menu` SET `component` = 'view.sales_price-policy'
WHERE `route_name` = 'sales_price_policy';
