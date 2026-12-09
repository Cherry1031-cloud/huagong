-- The field-permission menu pointed at a view key the frontend does not
-- register, which broke dynamic route generation for every user.

UPDATE `sys_menu`
SET `component` = 'view.system_field-permission'
WHERE `route_name` = 'system_fieldpermission';
