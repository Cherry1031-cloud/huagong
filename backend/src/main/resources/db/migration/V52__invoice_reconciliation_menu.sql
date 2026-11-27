-- Invoice / receivable reconciliation page.

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6620, 1, 6000, 'finance_invoice_recon', '发票应收对账', 'C', '/finance/invoice_recon', 'view.finance_invoice_recon', NULL, 'fin:invoice:query', 'carbon:chart-line', 5, 1, 1, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 6620
FROM `sys_role` r
WHERE r.`id` IN (1, 2, 7);
