-- Minimal monolith quality-inspection module: incoming / in-process / outgoing
-- inspection with a simplified AQL sampling suggestion, attachments and print.

CREATE TABLE IF NOT EXISTS `qc_inspection` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `company_id`        BIGINT        NULL,
    `code`              VARCHAR(50)   NOT NULL,
    `inspection_type`   VARCHAR(20)   NOT NULL,
    `product_id`        BIGINT        NULL,
    `product_name`      VARCHAR(200)  NOT NULL,
    `batch_no`          VARCHAR(50)   NULL,
    `supplier_id`       BIGINT        NULL,
    `purchase_order_id` BIGINT        NULL,
    `quantity`          DECIMAL(18,4) NOT NULL DEFAULT 0,
    `sample_size`       DECIMAL(18,4) NOT NULL DEFAULT 0,
    `aql`               DECIMAL(8,4)  NOT NULL DEFAULT 1.5,
    `acceptance_number` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `inspector_id`      BIGINT        NULL,
    `inspected_at`      DATETIME(3)   NULL,
    `conclusion`        VARCHAR(500)  NULL,
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_qc_inspection_code` (`tenant_id`, `code`),
    KEY `idx_qc_inspection_status` (`tenant_id`, `status`, `created_at`),
    KEY `idx_qc_inspection_batch` (`tenant_id`, `batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(620, 1, 'QUALITY', '质检单编号', 'QC', 'yyyyMMdd', 4, 'DAILY', 0, '', 1);

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(4120, 1, 0, 'quality', '质量管理', 'M', '/quality', 'layout.base', '/quality/inspection',
 'qua:inspection:query', 'carbon:certificate-check', 8, 1, 1, 0, 1),
(4121, 1, 4120, 'quality_inspection', '质检单', 'C', '/quality/inspection',
 'view.quality_inspection', NULL, 'qua:inspection:query', 'carbon:task-approved', 1, 1, 1, 0, 1),
(4122, 1, 4121, 'quality_inspection_query', '查询', 'F', '', '', NULL,
 'qua:inspection:query', NULL, 1, 0, 0, 0, 1),
(4123, 1, 4121, 'quality_inspection_create', '新增', 'F', '', '', NULL,
 'qua:inspection:create', NULL, 2, 0, 0, 0, 1),
(4124, 1, 4121, 'quality_inspection_update', '修改', 'F', '', '', NULL,
 'qua:inspection:update', NULL, 3, 0, 0, 0, 1),
(4125, 1, 4121, 'quality_inspection_delete', '删除', 'F', '', '', NULL,
 'qua:inspection:delete', NULL, 4, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_STOCK', 'R_PURCHASE')
  AND m.`id` IN (4120, 4121, 4122, 4123, 4124, 4125);
