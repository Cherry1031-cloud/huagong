-- Business theme reports: grouped summaries over existing documents.

INSERT INTO `sys_report_definition`
(`id`, `tenant_id`, `code`, `name`, `category`, `description`, `handler_key`,
 `param_schema`, `permission`, `sort`, `status`) VALUES
(7130, 1, 'SALES_CUSTOMER_SUMMARY', '客户销售汇总', '销售',
 '按客户汇总合同数与合同金额', 'SALES_CUSTOMER_SUMMARY',
 '[{"key":"keyword","label":"客户","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 4, 1),
(7140, 1, 'SALES_MONTHLY_TREND', '销售月度趋势', '销售',
 '按签约月份汇总合同数、客户数与合同金额', 'SALES_MONTHLY_TREND',
 '[{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 5, 1),
(7150, 1, 'PURCHASE_SUPPLIER_SUMMARY', '供应商采购汇总', '采购',
 '按供应商汇总采购单数、数量与金额', 'PURCHASE_SUPPLIER_SUMMARY',
 '[{"key":"keyword","label":"供应商","type":"STRING","required":false},{"key":"startDate","label":"开始日期","type":"DATE","required":false},{"key":"endDate","label":"结束日期","type":"DATE","required":false}]',
 'report:query', 4, 1),
(7160, 1, 'INVENTORY_WAREHOUSE_SUMMARY', '仓库库存汇总', '库存',
 '按仓库汇总产品数、库存数量与采购成本价值', 'INVENTORY_WAREHOUSE_SUMMARY',
 '[{"key":"keyword","label":"仓库编码/名称","type":"STRING","required":false}]',
 'report:query', 4, 1);
