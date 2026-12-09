-- Minimal production module in the monolith: BOM, routing, work orders,
-- material issues, outsourcing, cost and batch linkage.

CREATE TABLE IF NOT EXISTS `mfg_bom` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `company_id`    BIGINT        NULL,
    `code`          VARCHAR(50)   NOT NULL,
    `product_id`    BIGINT        NULL,
    `product_name`  VARCHAR(200)  NOT NULL,
    `version`       VARCHAR(20)   NOT NULL DEFAULT 'V1',
    `status`        VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `row_version`   INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mfg_bom_code` (`tenant_id`, `code`),
    KEY `idx_mfg_bom_product` (`tenant_id`, `product_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_bom_item` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL DEFAULT 1,
    `bom_id`         BIGINT        NOT NULL,
    `component_id`   BIGINT        NULL,
    `sub_bom_id`     BIGINT        NULL,
    `component_name` VARCHAR(200)  NOT NULL,
    `quantity`       DECIMAL(18,4) NOT NULL,
    `loss_rate`      DECIMAL(8,4)  NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_bom_item_bom` (`tenant_id`, `bom_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_routing` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `code`        VARCHAR(50)  NOT NULL,
    `name`        VARCHAR(200) NOT NULL,
    `product_id`  BIGINT       NULL,
    `version`     VARCHAR(20)  NOT NULL DEFAULT 'V1',
    `status`      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    `remark`      VARCHAR(500) NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `row_version` INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mfg_routing_code` (`tenant_id`, `code`),
    KEY `idx_mfg_routing_product` (`tenant_id`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_routing_step` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL DEFAULT 1,
    `routing_id`       BIGINT        NOT NULL,
    `step_no`          INT           NOT NULL,
    `name`             VARCHAR(200)  NOT NULL,
    `work_center`      VARCHAR(100)  NULL,
    `setup_minutes`    DECIMAL(18,2) NOT NULL DEFAULT 0,
    `run_minutes_unit` DECIMAL(18,2) NOT NULL DEFAULT 0,
    `created_at`       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mfg_routing_step` (`tenant_id`, `routing_id`, `step_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_work_order` (
    `id`                 BIGINT        NOT NULL,
    `tenant_id`          BIGINT        NOT NULL DEFAULT 1,
    `company_id`         BIGINT        NULL,
    `code`               VARCHAR(50)   NOT NULL,
    `bom_id`             BIGINT        NOT NULL,
    `routing_id`         BIGINT        NULL,
    `product_id`         BIGINT        NULL,
    `product_name`       VARCHAR(200)  NOT NULL,
    `planned_quantity`   DECIMAL(18,4) NOT NULL,
    `completed_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`             VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `priority`           INT           NOT NULL DEFAULT 5,
    `planned_start`      DATE          NULL,
    `planned_end`        DATE          NULL,
    `material_cost`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `labor_cost`         DECIMAL(18,4) NOT NULL DEFAULT 0,
    `overhead_cost`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_cost`         DECIMAL(18,4) NOT NULL DEFAULT 0,
    `source_batch_no`    VARCHAR(50)   NULL,
    `finished_batch_no`  VARCHAR(50)   NULL,
    `remark`             VARCHAR(500)  NULL,
    `created_at`         DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`         DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`         DATETIME(3)   NULL,
    `row_version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mfg_wo_code` (`tenant_id`, `code`),
    KEY `idx_mfg_wo_status` (`tenant_id`, `status`),
    KEY `idx_mfg_wo_product` (`tenant_id`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_work_order_material` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `work_order_id`     BIGINT        NOT NULL,
    `component_id`      BIGINT        NULL,
    `component_name`    VARCHAR(200)  NOT NULL,
    `required_quantity` DECIMAL(18,4) NOT NULL,
    `issued_quantity`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_wo_material_wo` (`tenant_id`, `work_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_material_issue` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `work_order_id` BIGINT        NOT NULL,
    `component_id`  BIGINT        NULL,
    `quantity`      DECIMAL(18,4) NOT NULL,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_issue_wo` (`tenant_id`, `work_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_outsourcing` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `work_order_id` BIGINT        NOT NULL,
    `operation`     VARCHAR(200)  NOT NULL,
    `supplier_name` VARCHAR(200)  NOT NULL,
    `quantity`      DECIMAL(18,4) NOT NULL,
    `price`         DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`        VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_outsourcing_wo` (`tenant_id`, `work_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `mfg_batch_link` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL DEFAULT 1,
    `work_order_id`     BIGINT        NOT NULL,
    `source_batch_no`   VARCHAR(50)   NOT NULL,
    `finished_batch_no` VARCHAR(50)   NOT NULL,
    `quantity`          DECIMAL(18,4) NOT NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_batch_link_wo` (`tenant_id`, `work_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(4130, 1, 0, 'manufacturing', '生产管理', 'M', '/manufacturing', 'layout.base', '/manufacturing/work-order',
 'mfg:workorder:query', 'carbon:industry', 9, 1, 1, 0, 1),
(4131, 1, 4130, 'manufacturing_work-order', '生产工单', 'C', '/manufacturing/work-order',
 'view.manufacturing_work-order', NULL, 'mfg:workorder:query', 'carbon:list-checked', 1, 1, 1, 0, 1),
(4132, 1, 4131, 'manufacturing_work-order_query', '查询', 'F', '', '', NULL, 'mfg:workorder:query', NULL, 1, 0, 0, 0, 1),
(4133, 1, 4131, 'manufacturing_work-order_create', '新增', 'F', '', '', NULL, 'mfg:workorder:create', NULL, 2, 0, 0, 0, 1),
(4134, 1, 4131, 'manufacturing_work-order_update', '修改/操作', 'F', '', '', NULL, 'mfg:workorder:update', NULL, 3, 0, 0, 0, 1),
(4135, 1, 4131, 'manufacturing_work-order_delete', '删除', 'F', '', '', NULL, 'mfg:workorder:delete', NULL, 4, 0, 0, 0, 1),
(4136, 1, 4130, 'manufacturing_bom', 'BOM', 'F', '', '', NULL, 'mfg:bom:query', NULL, 2, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r CROSS JOIN `sys_menu` m
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP')
  AND m.`id` IN (4130, 4131, 4132, 4133, 4134, 4135, 4136);
