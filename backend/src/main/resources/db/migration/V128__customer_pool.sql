-- Customer public pool: customers whose owner is cleared enter the pool and can
-- be claimed by a salesperson or (re)assigned by a manager. Every movement is
-- recorded in crm_customer_pool_log.
--
-- Column additions are guarded so this script is safe to re-run after a partial
-- DDL failure (MySQL DDL is not transactional).

SET @col := (SELECT COUNT(*) FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'crm_customer'
               AND column_name = 'pool_status');
SET @sql := IF(@col = 0,
    'ALTER TABLE `crm_customer` ADD COLUMN `pool_status` VARCHAR(20) NOT NULL DEFAULT ''OWNED'' AFTER `owner_id`, ADD COLUMN `pool_at` DATETIME(3) NULL AFTER `pool_status`, ADD COLUMN `pool_reason` VARCHAR(255) NULL AFTER `pool_at`',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx := (SELECT COUNT(*) FROM information_schema.statistics
             WHERE table_schema = DATABASE() AND table_name = 'crm_customer'
               AND index_name = 'idx_customer_pool');
SET @sql := IF(@idx = 0,
    'ALTER TABLE `crm_customer` ADD KEY `idx_customer_pool` (`tenant_id`, `pool_status`, `pool_at`)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `crm_customer_pool_log` (
    `id`            BIGINT       NOT NULL,
    `tenant_id`     BIGINT       NOT NULL DEFAULT 1,
    `customer_id`   BIGINT       NOT NULL,
    `action`        VARCHAR(20)  NOT NULL,
    `from_owner_id` BIGINT       NULL,
    `to_owner_id`   BIGINT       NULL,
    `operator_id`   BIGINT       NOT NULL,
    `reason`        VARCHAR(255) NULL,
    `created_at`    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_customer_pool_log` (`tenant_id`, `customer_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT IGNORE INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`,
 `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`)
VALUES
(2230, 1, 2100, 'crm_customer_pool', '客户公海', 'F', '', '', NULL,
 'crm:customer:pool', NULL, 5, 0, 0, 0, 1),
(2231, 1, 2100, 'crm_customer_pool_manage', '公海分配回收', 'F', '', '', NULL,
 'crm:customer:pool:manage', NULL, 6, 0, 0, 0, 1);

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 2230 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_SALES_MANAGER', 'R_SALES');

INSERT IGNORE INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, 2231 FROM `sys_role` r
WHERE r.`code` IN ('R_SUPER', 'R_ADMIN', 'R_GROUP', 'R_SALES_MANAGER');
