-- Correct menu icons that referenced names absent from the bundled Carbon set,
-- and guarantee an icon for every core menu across platform and tenant workspaces.

UPDATE `sys_menu`
SET `icon` = 'carbon:inventory-management'
WHERE `route_name` = 'inventory' OR `icon` = 'carbon:warehouse';

UPDATE `sys_menu`
SET `icon` = 'carbon:calendar'
WHERE `route_name` IN ('performance_attendance', 'performance_leave')
   OR `icon` = 'carbon:calendar-heat';

UPDATE `sys_menu`
SET `icon` = 'carbon:document'
WHERE `route_name` LIKE 'system_audit%' OR `icon` = 'carbon:document-audit';

UPDATE `sys_menu`
SET `icon` = 'carbon:wallet'
WHERE `route_name` = 'finance_bank_accounts' OR `icon` = 'carbon:bank';

-- Any remaining menu without an icon gets the bundled generic menu icon.
UPDATE `sys_menu`
SET `icon` = 'carbon:menu'
WHERE `type` IN ('M', 'C')
  AND (`icon` IS NULL OR `icon` = '');
