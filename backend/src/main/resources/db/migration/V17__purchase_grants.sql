-- Purchase menus are for super admin, admin and purchase roles only.
DELETE rm
FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`id` = rm.`menu_id`
WHERE m.`id` IN (5000, 5100, 5200, 5110, 5111, 5112, 5113, 5210, 5211, 5212, 5213, 5214, 5215, 5216)
  AND rm.`role_id` NOT IN (1, 2, 5);
