-- Every tenant must have the base currency. Older tenant provisioning did not
-- copy fin_currency, so invoice/contract creation failed with
-- "币种不存在或已停用：CNY" for those tenants.

UPDATE `fin_currency`
SET `status` = 1,
    `rate_to_base` = 1,
    `deleted_at` = NULL,
    `updated_at` = NOW(3)
WHERE `code` = 'CNY'
  AND (`status` <> 1 OR `rate_to_base` <> 1 OR `deleted_at` IS NOT NULL);

INSERT INTO `fin_currency`
(`id`, `tenant_id`, `code`, `name`, `symbol`, `rate_to_base`, `status`, `remark`)
SELECT UUID_SHORT(), t.`id`, 'CNY', '人民币', '¥', 1, 1, '本位币'
FROM `sys_tenant` t
WHERE NOT EXISTS (
    SELECT 1 FROM `fin_currency` c
    WHERE c.`tenant_id` = t.`id` AND c.`code` = 'CNY'
);
