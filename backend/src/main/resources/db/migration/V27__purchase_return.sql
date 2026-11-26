-- M13-02 purchase returns.

CREATE TABLE `pur_return` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `code`              VARCHAR(50)   NOT NULL,
    `supplier_id`       BIGINT        NOT NULL,
    `purchase_order_id` BIGINT        NULL,
    `warehouse_id`      BIGINT        NOT NULL,
    `return_date`       DATE          NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_return_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `pur_return_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `return_id`    BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `product_name` VARCHAR(200)  NOT NULL,
    `unit`         VARCHAR(20)   NULL,
    `quantity`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`       VARCHAR(255)  NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_return_item_doc` (`tenant_id`, `return_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(612, 1, 'PURCHASE_RETURN', '采购退货单编号', 'CT', '', 6, 'NEVER', 0, '', 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(5300, 1, 5000, 'purchase_return', '采购退货', 'C', '/purchase/return', 'view.purchase_return', NULL, 'pur:return:query', 'carbon:undo', 3, 1, 1, 0, 1),
(5310, 1, 5300, 'purchase_return_query',   '查询', 'F', '', '', NULL, 'pur:return:query',   NULL, 1, 0, 0, 0, 1),
(5311, 1, 5300, 'purchase_return_create',  '新增', 'F', '', '', NULL, 'pur:return:create',  NULL, 2, 0, 0, 0, 1),
(5312, 1, 5300, 'purchase_return_update',  '修改', 'F', '', '', NULL, 'pur:return:update',  NULL, 3, 0, 0, 0, 1),
(5313, 1, 5300, 'purchase_return_delete',  '删除', 'F', '', '', NULL, 'pur:return:delete',  NULL, 4, 0, 0, 0, 1),
(5314, 1, 5300, 'purchase_return_confirm', '确认退货', 'F', '', '', NULL, 'pur:return:confirm', NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 5)
  AND m.`id` IN (5300, 5310, 5311, 5312, 5313, 5314);
