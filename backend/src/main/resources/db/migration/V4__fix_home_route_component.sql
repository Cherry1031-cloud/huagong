-- A first-level single route must declare layout$view so elegant-router can wrap it.
UPDATE `sys_menu`
SET `component` = 'layout.base$view.home'
WHERE `id` = 999 AND `route_name` = 'home';
