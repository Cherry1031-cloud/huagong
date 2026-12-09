-- Two menus only worked in specific deployments and showed up as broken
-- entries in the production monolith:
--
-- 1) 在线用户 is served by identity-service (/api/v1/system/sessions). The
--    monolith is stateless JWT and has no such controller, so the page
--    returned A0404 "资源不存在". Disable the menu until the identity
--    service is enabled for a deployment.
-- 2) 权限模板 and 审批回调 are served by identity-service and
--    approval-service respectively. The monolith has no matching
--    controllers, so both pages also returned A0404.
-- 3) 银企直连 requires an external bank gateway and is out of the current
--    project scope. Keep the backend capability dormant, but do not show an
--    empty, unusable page.

UPDATE `sys_menu`
SET `status` = 0, `visible` = 0
WHERE `route_name` IN (
  'system_sessions',
  'system_session_kick',
  'system_permission_templates',
  'system_approval_callbacks',
  'approval_callback_retry',
  'finance_bank_channels',
  'finance_bank_channel_query',
  'finance_bank_channel_save',
  'finance_bank_channel_sync'
);
