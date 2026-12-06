-- Inventory-owned tables for tenant_<id>_inventory.

CREATE TABLE `inv_product` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL,
    `code`           VARCHAR(50)   NOT NULL,
    `name`           VARCHAR(200)  NOT NULL,
    `spec`           VARCHAR(100)  NULL,
    `category`       VARCHAR(50)   NULL,
    `unit`           VARCHAR(20)   NULL,
    `barcode`        VARCHAR(100)  NULL,
    `purchase_price` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `sale_price`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `safety_stock`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`         TINYINT       NOT NULL DEFAULT 1,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_product_tenant_code` (`tenant_id`, `code`),
    KEY `idx_product_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_warehouse` (
    `id`         BIGINT       NOT NULL,
    `tenant_id`  BIGINT       NOT NULL,
    `code`       VARCHAR(50)  NOT NULL,
    `name`       VARCHAR(100) NOT NULL,
    `address`    VARCHAR(255) NULL,
    `manager`    VARCHAR(64)  NULL,
    `phone`      VARCHAR(32)  NULL,
    `status`     TINYINT      NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500) NULL,
    `created_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)  NULL,
    `version`    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_warehouse_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_location` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL,
    `warehouse_id` BIGINT       NOT NULL,
    `code`         VARCHAR(50)  NOT NULL,
    `name`         VARCHAR(100) NOT NULL,
    `status`       TINYINT      NOT NULL DEFAULT 1,
    `remark`       VARCHAR(500) NULL,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_location_code` (`tenant_id`, `warehouse_id`, `code`),
    KEY `idx_location_warehouse` (`tenant_id`, `warehouse_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_inventory` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `warehouse_id` BIGINT        NOT NULL,
    `quantity`     DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inventory_product_warehouse` (`tenant_id`, `product_id`, `warehouse_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_inventory_transaction` (
    `id`          BIGINT        NOT NULL,
    `tenant_id`   BIGINT        NOT NULL,
    `product_id`  BIGINT        NOT NULL,
    `warehouse_id` BIGINT       NOT NULL,
    `biz_type`    VARCHAR(20)   NOT NULL,
    `biz_id`      BIGINT        NULL,
    `biz_no`      VARCHAR(50)   NULL,
    `batch_no`    VARCHAR(50)   NULL,
    `expiry_date` DATE          NULL,
    `direction`   VARCHAR(10)   NOT NULL,
    `quantity`    DECIMAL(18,4) NOT NULL,
    `before_qty`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `after_qty`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `occurred_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `created_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_stock_tx_product` (`tenant_id`, `product_id`, `warehouse_id`),
    KEY `idx_stock_tx_time` (`tenant_id`, `occurred_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_batch` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL,
    `product_id`      BIGINT        NOT NULL,
    `warehouse_id`    BIGINT        NOT NULL,
    `batch_no`        VARCHAR(50)   NOT NULL,
    `production_date` DATE          NULL,
    `expiry_date`     DATE          NULL,
    `quantity`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_batch_product_wh_no` (`tenant_id`, `product_id`, `warehouse_id`, `batch_no`),
    KEY `idx_batch_expiry` (`tenant_id`, `expiry_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_in` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL,
    `code`           VARCHAR(50)   NOT NULL,
    `warehouse_id`   BIGINT        NOT NULL,
    `biz_date`       DATE          NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stock_in_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_in_item` (
    `id`              BIGINT        NOT NULL,
    `tenant_id`       BIGINT        NOT NULL,
    `stock_in_id`     BIGINT        NOT NULL,
    `product_id`      BIGINT        NOT NULL,
    `product_name`    VARCHAR(200)  NOT NULL,
    `batch_no`        VARCHAR(50)   NULL,
    `production_date` DATE          NULL,
    `expiry_date`     DATE          NULL,
    `unit`            VARCHAR(20)   NULL,
    `quantity`        DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `amount`          DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`          VARCHAR(255)  NULL,
    `created_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)   NULL,
    `version`         INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_stock_in_item_doc` (`tenant_id`, `stock_in_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_out` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL,
    `code`           VARCHAR(50)   NOT NULL,
    `warehouse_id`   BIGINT        NOT NULL,
    `biz_date`       DATE          NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`   DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stock_out_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stock_out_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `stock_out_id` BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `product_name` VARCHAR(200)  NOT NULL,
    `batch_no`     VARCHAR(50)   NULL,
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
    KEY `idx_stock_out_item_doc` (`tenant_id`, `stock_out_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_transfer` (
    `id`                BIGINT        NOT NULL,
    `tenant_id`         BIGINT        NOT NULL,
    `code`              VARCHAR(50)   NOT NULL,
    `from_warehouse_id` BIGINT        NOT NULL,
    `to_warehouse_id`   BIGINT        NOT NULL,
    `biz_date`          DATE          NULL,
    `status`            VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `total_amount`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`            VARCHAR(500)  NULL,
    `created_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`        DATETIME(3)   NULL,
    `version`           INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_transfer_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_transfer_item` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL,
    `transfer_id`  BIGINT        NOT NULL,
    `product_id`   BIGINT        NOT NULL,
    `product_name` VARCHAR(200)  NOT NULL,
    `batch_no`     VARCHAR(50)   NULL,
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
    KEY `idx_transfer_item_doc` (`tenant_id`, `transfer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stocktake` (
    `id`             BIGINT        NOT NULL,
    `tenant_id`      BIGINT        NOT NULL,
    `code`           VARCHAR(50)   NOT NULL,
    `warehouse_id`   BIGINT        NOT NULL,
    `biz_date`       DATE          NULL,
    `status`         VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    `total_quantity` DECIMAL(18,4) NOT NULL DEFAULT 0,
    `diff_quantity`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`         VARCHAR(500)  NULL,
    `created_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`     DATETIME(3)   NULL,
    `version`        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_stocktake_tenant_code` (`tenant_id`, `code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_stocktake_item` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL,
    `stocktake_id`  BIGINT        NOT NULL,
    `product_id`    BIGINT        NOT NULL,
    `product_name`  VARCHAR(200)  NOT NULL,
    `unit`          VARCHAR(20)   NULL,
    `book_qty`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `actual_qty`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `diff_qty`      DECIMAL(18,4) NOT NULL DEFAULT 0,
    `unit_price`    DECIMAL(18,4) NOT NULL DEFAULT 0,
    `remark`        VARCHAR(255)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_stocktake_item_doc` (`tenant_id`, `stocktake_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inv_serial_number` (
    `id`              BIGINT       NOT NULL,
    `tenant_id`       BIGINT       NOT NULL,
    `product_id`      BIGINT       NOT NULL,
    `warehouse_id`    BIGINT       NOT NULL,
    `batch_no`        VARCHAR(50)  NULL,
    `serial_no`       VARCHAR(100) NOT NULL,
    `status`          VARCHAR(20)  NOT NULL DEFAULT 'IN_STOCK',
    `source_biz_type` VARCHAR(20)  NULL,
    `source_biz_id`   BIGINT       NULL,
    `created_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`      DATETIME(3)  NULL,
    `version`         INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_serial_tenant_no` (`tenant_id`, `serial_no`),
    KEY `idx_serial_product` (`tenant_id`, `product_id`, `warehouse_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inventory_outbox` (
    `id`             BIGINT       NOT NULL,
    `tenant_id`      BIGINT       NOT NULL,
    `isolation_mode` VARCHAR(20)  NOT NULL,
    `aggregate_type` VARCHAR(64)  NOT NULL,
    `aggregate_id`   VARCHAR(64)  NOT NULL,
    `event_type`     VARCHAR(100) NOT NULL,
    `payload`        TEXT         NOT NULL,
    `status`         VARCHAR(20)  NOT NULL,
    `attempts`       INT          NOT NULL DEFAULT 0,
    `last_error`     VARCHAR(1000) NULL,
    `created_at`     TIMESTAMP    NOT NULL,
    `published_at`   TIMESTAMP    NULL,
    PRIMARY KEY (`id`),
    KEY `idx_inventory_outbox_status` (`status`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
