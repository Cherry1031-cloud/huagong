-- COA / MSDS documents for the monolith quality module.

CREATE TABLE IF NOT EXISTS `qc_coa` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL DEFAULT 1,
    `company_id`   BIGINT       NULL,
    `code`         VARCHAR(50)  NOT NULL,
    `lot_id`       BIGINT       NULL,
    `product_name` VARCHAR(200) NOT NULL,
    `batch_no`     VARCHAR(50)  NULL,
    `content`      MEDIUMTEXT   NOT NULL,
    `status`       VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    `issued_at`    DATETIME(3)  NULL,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_qc_coa_code` (`tenant_id`, `code`),
    KEY `idx_qc_coa_lot` (`tenant_id`, `lot_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `qc_msds` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL DEFAULT 1,
    `product_id`   BIGINT       NULL,
    `product_name` VARCHAR(200) NOT NULL,
    `doc_version`  VARCHAR(20)  NOT NULL,
    `content`      MEDIUMTEXT   NOT NULL,
    `status`       VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_qc_msds_product` (`tenant_id`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_number_rule`
(`id`, `tenant_id`, `code`, `name`, `prefix`, `date_pattern`, `seq_length`, `reset_cycle`, `current_seq`, `current_period`, `status`) VALUES
(621, 1, 'COA', 'COA编号', 'COA', 'yyyyMMdd', 4, 'DAILY', 0, '', 1);

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(4126, 1, 4120, 'quality_coa', 'COA', 'F', '', '', NULL, 'qua:coa:query', NULL, 2, 0, 0, 0, 1),
(4127, 1, 4120, 'quality_coa_manage', 'COA维护', 'F', '', '', NULL, 'qua:coa:manage', NULL, 3, 0, 0, 0, 1),
(4128, 1, 4120, 'quality_msds', 'MSDS', 'F', '', '', NULL, 'qua:msds:query', NULL, 4, 0, 0, 0, 1),
(4129, 1, 4120, 'quality_msds_manage', 'MSDS维护', 'F', '', '', NULL, 'qua:msds:manage', NULL, 5, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r CROSS JOIN `sys_menu` m
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_STOCK')
  AND m.`id` IN (4126, 4127, 4128, 4129);
