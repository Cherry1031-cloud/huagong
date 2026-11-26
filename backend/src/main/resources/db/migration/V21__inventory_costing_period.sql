-- M10 moving average cost and month-end close.

ALTER TABLE `inv_inventory`
    ADD COLUMN `avg_cost` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `quantity`;

UPDATE `inv_inventory` i
JOIN `inv_product` p ON p.`id` = i.`product_id`
SET i.`avg_cost` = p.`purchase_price`
WHERE i.`avg_cost` = 0 AND p.`purchase_price` > 0;

ALTER TABLE `inv_inventory_transaction`
    ADD COLUMN `unit_cost`   DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `unit_price`,
    ADD COLUMN `cost_amount` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `unit_cost`;

CREATE TABLE `fin_period` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL DEFAULT 1,
    `period`     VARCHAR(7)   NOT NULL,
    `status`     VARCHAR(10)  NOT NULL DEFAULT 'OPEN',
    `closed_at`  DATETIME(3)  NULL,
    `closed_by`  BIGINT       NULL,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_period_tenant` (`tenant_id`, `period`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(6300, 1, 6000, 'finance_period', '月结管理', 'C', '/finance/period', 'view.finance_period', NULL, 'fin:period:query', 'carbon:calendar', 3, 1, 1, 0, 1),
(6310, 1, 6300, 'finance_period_query',  '查询',   'F', '', '', NULL, 'fin:period:query',  NULL, 1, 0, 0, 0, 1),
(6311, 1, 6300, 'finance_period_close',  '月结',   'F', '', '', NULL, 'fin:period:close',  NULL, 2, 0, 0, 0, 1),
(6312, 1, 6300, 'finance_period_reopen', '反月结', 'F', '', '', NULL, 'fin:period:reopen', NULL, 3, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 7)
  AND m.`id` IN (6300, 6310, 6311, 6312);
