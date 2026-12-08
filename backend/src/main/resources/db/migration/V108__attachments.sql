-- Business-document attachments. Files stay in sys_file; this table binds
-- them to a document so customers, contracts, invoices and quality records
-- can carry scans and photos.

CREATE TABLE `sys_attachment` (
    `id`          BIGINT      NOT NULL,
    `tenant_id`   BIGINT      NOT NULL,
    `biz_type`    VARCHAR(40) NOT NULL,
    `biz_id`      BIGINT      NOT NULL,
    `file_id`     BIGINT      NOT NULL,
    `created_by`  BIGINT      NULL,
    `created_at`  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3) NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_attachment_file` (`tenant_id`, `biz_type`, `biz_id`, `file_id`),
    KEY `idx_attachment_biz` (`tenant_id`, `biz_type`, `biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
