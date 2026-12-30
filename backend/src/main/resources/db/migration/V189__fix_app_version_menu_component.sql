-- Fix APP 版本管理 menu view component key (V177 wrote view.system_app_version with underscore,
-- while elegant-router registers folder system/app-version as key 'system_app-version').
-- Without this fix dynamic route transform cannot find the view and drops route 1180 from Vue Router.
UPDATE sys_menu
   SET component = 'view.system_app-version',
       updated_at = NOW(3)
 WHERE id = 1180
   AND component = 'view.system_app_version'
   AND deleted_at IS NULL;
