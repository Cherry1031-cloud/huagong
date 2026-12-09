-- Batch lineage: source (raw/intermediate) batch -> finished batch.

CREATE TABLE `inv_batch_link` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `company_id`        BIGINT        NULL,
    `source_product_id` BIGINT        NOT NULL,
    `source_batch_no`   VARCHAR(50)   NOT NULL,
    `target_product_id` BIGINT        NOT NULL,
    `target_batch_no`   VARCHAR(50)   NOT NULL,
    `quantity`          DECIMAL(18,4) NOT NULL,
    `remark`            VARCHAR(255)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_batch_link_source` (`tenant_id`, `source_product_id`, `source_batch_no`),
    KEY `idx_batch_link_target` (`tenant_id`, `target_product_id`, `target_batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(1156, 1, 1153, 'inventory_batch_link', '批次关联', 'F', '', '', NULL,
 'inv:batch:link', NULL, 1, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 1156 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_INVENTORY');
