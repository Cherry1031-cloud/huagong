-- Top-level dynamic routes must not contain "_" (the frontend treats it as a
-- nesting separator), so use a hyphenated route name for the billing portal.

UPDATE `sys_menu` SET `route_name` = 'billing-my' WHERE `route_name` = 'billing_my';
