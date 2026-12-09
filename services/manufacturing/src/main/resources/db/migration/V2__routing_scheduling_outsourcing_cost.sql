-- Routing, scheduling, outsourcing, cost collection and batch linkage.

CREATE TABLE `mfg_routing` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL,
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

CREATE TABLE `mfg_routing_step` (
    `id`               BIGINT        NOT NULL,
    `tenant_id`        BIGINT        NOT NULL,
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

ALTER TABLE `mfg_bom_item`
    ADD COLUMN `sub_bom_id` BIGINT NULL AFTER `component_id`;

ALTER TABLE `mfg_work_order`
    ADD COLUMN `routing_id` BIGINT NULL AFTER `bom_id`,
    ADD COLUMN `priority` INT NOT NULL DEFAULT 5 AFTER `status`,
    ADD COLUMN `material_cost` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `planned_end`,
    ADD COLUMN `labor_cost` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `material_cost`,
    ADD COLUMN `overhead_cost` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `labor_cost`,
    ADD COLUMN `total_cost` DECIMAL(18,4) NOT NULL DEFAULT 0 AFTER `overhead_cost`,
    ADD COLUMN `source_batch_no` VARCHAR(50) NULL AFTER `total_cost`,
    ADD COLUMN `finished_batch_no` VARCHAR(50) NULL AFTER `source_batch_no`;

CREATE TABLE `mfg_outsourcing` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL,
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

CREATE TABLE `mfg_batch_link` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `work_order_id`     BIGINT        NOT NULL,
    `source_batch_no`   VARCHAR(50)   NOT NULL,
    `finished_batch_no` VARCHAR(50)   NOT NULL,
    `quantity`          DECIMAL(18,4) NOT NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_mfg_batch_link_wo` (`tenant_id`, `work_order_id`),
    KEY `idx_mfg_batch_link_source` (`tenant_id`, `source_batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
