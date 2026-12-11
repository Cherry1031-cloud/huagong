-- Repair contract line items that lost product_id when a contract was edited
-- by an older frontend build. Prefer the originating quotation line, then a
-- unique product-name match inside the same tenant.

UPDATE `sal_contract_item` ci
JOIN `sal_quotation` q
  ON q.`contract_id` = ci.`contract_id`
 AND q.`tenant_id` = ci.`tenant_id`
 AND q.`deleted_at` IS NULL
JOIN `sal_quotation_item` qi
  ON qi.`quotation_id` = q.`id`
 AND qi.`tenant_id` = ci.`tenant_id`
 AND qi.`line_no` = ci.`line_no`
 AND qi.`product_name` = ci.`product_name`
 AND qi.`deleted_at` IS NULL
SET ci.`product_id` = qi.`product_id`
WHERE ci.`product_id` IS NULL
  AND qi.`product_id` IS NOT NULL
  AND ci.`deleted_at` IS NULL;

UPDATE `sal_contract_item` ci
JOIN (
    SELECT `tenant_id`, `name`, MIN(`id`) AS `product_id`
    FROM `inv_product`
    WHERE `deleted_at` IS NULL
    GROUP BY `tenant_id`, `name`
    HAVING COUNT(*) = 1
) p ON p.`tenant_id` = ci.`tenant_id` AND p.`name` = ci.`product_name`
SET ci.`product_id` = p.`product_id`
WHERE ci.`product_id` IS NULL
  AND ci.`deleted_at` IS NULL;
