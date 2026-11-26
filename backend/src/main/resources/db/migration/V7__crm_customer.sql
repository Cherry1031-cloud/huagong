-- M1-01 customer and contact.

CREATE TABLE `crm_customer` (
    `id`            BIGINT        NOT NULL,
    `tenant_id`     BIGINT        NOT NULL DEFAULT 1,
    `code`          VARCHAR(50)   NOT NULL,
    `name`          VARCHAR(200)  NOT NULL,
    `short_name`    VARCHAR(100)  NULL,
    `type`          VARCHAR(20)   NOT NULL DEFAULT 'COMPANY',
    `category`      VARCHAR(50)   NULL,
    `level`         VARCHAR(20)   NULL,
    `source`        VARCHAR(50)   NULL,
    `industry`      VARCHAR(50)   NULL,
    `region`        VARCHAR(100)  NULL,
    `owner_id`      BIGINT        NULL,
    `dept_id`       BIGINT        NULL,
    `phone`         VARCHAR(50)   NULL,
    `email`         VARCHAR(128)  NULL,
    `tax_no`        VARCHAR(64)   NULL,
    `address`       VARCHAR(255)  NULL,
    `credit_limit`  DECIMAL(18,4) NOT NULL DEFAULT 0,
    `status`        TINYINT       NOT NULL DEFAULT 1,
    `remark`        VARCHAR(500)  NULL,
    `created_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`    DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`    DATETIME(3)   NULL,
    `version`       INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_customer_tenant_code` (`tenant_id`, `code`),
    KEY `idx_customer_owner` (`tenant_id`, `owner_id`),
    KEY `idx_customer_dept` (`tenant_id`, `dept_id`),
    KEY `idx_customer_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `crm_contact` (
    `id`           BIGINT       NOT NULL,
    `tenant_id`    BIGINT       NOT NULL DEFAULT 1,
    `customer_id`  BIGINT       NOT NULL,
    `name`         VARCHAR(100) NOT NULL,
    `gender`       VARCHAR(10)  NULL,
    `title`        VARCHAR(100) NULL,
    `phone`        VARCHAR(50)  NULL,
    `mobile`       VARCHAR(50)  NULL,
    `email`        VARCHAR(128) NULL,
    `wechat`       VARCHAR(100) NULL,
    `is_primary`   TINYINT      NOT NULL DEFAULT 0,
    `remark`       VARCHAR(500) NULL,
    `created_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)  NULL,
    `version`      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_contact_customer` (`tenant_id`, `customer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(2000, 1, 0,    'crm',                 '客户管理', 'M', '/crm',          'layout.base',       NULL, NULL,                    'carbon:user-multiple', 2, 1, 1, 0, 1),
(2100, 1, 2000, 'crm_customer',        '客户列表', 'C', '/crm/customer', 'view.crm_customer', NULL, 'crm:customer:query',    'carbon:list',          1, 1, 1, 0, 1),
(2200, 1, 2100, 'crm_customer_query',  '查询',     'F', '',              '',                  NULL, 'crm:customer:query',    NULL, 1, 0, 0, 0, 1),
(2201, 1, 2100, 'crm_customer_create', '新增',     'F', '',              '',                  NULL, 'crm:customer:create',   NULL, 2, 0, 0, 0, 1),
(2202, 1, 2100, 'crm_customer_update', '修改',     'F', '',              '',                  NULL, 'crm:customer:update',   NULL, 3, 0, 0, 0, 1),
(2203, 1, 2100, 'crm_customer_delete', '删除',     'F', '',              '',                  NULL, 'crm:customer:delete',   NULL, 4, 0, 0, 0, 1),
(2210, 1, 2100, 'crm_contact_create',  '新增联系人', 'F', '',            '',                  NULL, 'crm:contact:create',    NULL, 5, 0, 0, 0, 1),
(2211, 1, 2100, 'crm_contact_update',  '修改联系人', 'F', '',            '',                  NULL, 'crm:contact:update',    NULL, 6, 0, 0, 0, 1),
(2212, 1, 2100, 'crm_contact_delete',  '删除联系人', 'F', '',            '',                  NULL, 'crm:contact:delete',    NULL, 7, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4)
  AND m.`id` IN (2000, 2100, 2200, 2201, 2202, 2203, 2210, 2211, 2212);
