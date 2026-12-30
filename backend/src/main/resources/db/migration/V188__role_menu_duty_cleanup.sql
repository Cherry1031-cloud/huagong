-- V188: Duty-aligned menu cleanup for R_STOCK and R_PURCHASE under "boss handles purchase/inbound".
-- Plain R_SALES menu hiding for sales_delivery/sales_return is handled in RouteService so the
-- V185 "sales drafts delivery, boss confirms" API permissions remain intact.

-- 1) R_STOCK previously saw "Sales -> Sales Delivery" with create/update/delete buttons and no stock menus.
--    Remove sales_delivery menu + its button rows and the sales root directory from R_STOCK.
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE r.`code` = 'R_STOCK'
  AND r.`deleted_at` IS NULL
  AND (m.`id` IN (3000, 3800) OR m.`parent_id` = 3800);

-- 2) R_PURCHASE / R_STOCK had the top-level "系统管理" directory (1000) with only F-type file buttons beneath it,
--    rendering an empty non-functional sidebar group. Remove the directory row (1000) only;
--    keep 1158/1159 (system:file:upload / download) so attachment upload/download keeps working.
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
WHERE r.`code` IN ('R_PURCHASE', 'R_STOCK')
  AND r.`deleted_at` IS NULL
  AND rm.`menu_id` = 1000;

-- 3) Remove mobile H5 subtree grants (9000 + mobile_* children) from R_PURCHASE / R_STOCK.
--    PC routes already exclude them; removing these role_menu rows also drops non-duty permissions
--    (crm:followup:query from 9300, fin:receivable:query from 9400) that existed without matching PC menus.
--    approval:query and approval:act remain granted via approval_center buttons (8110/8111/8112).
DELETE rm FROM `sys_role_menu` rm
JOIN `sys_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = rm.`tenant_id`
JOIN `sys_menu` m ON m.`id` = rm.`menu_id` AND m.`tenant_id` = rm.`tenant_id`
WHERE r.`code` IN ('R_PURCHASE', 'R_STOCK')
  AND r.`deleted_at` IS NULL
  AND (m.`id` = 9000 OR m.`parent_id` = 9000);
