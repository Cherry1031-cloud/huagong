-- M1-02 customer follow-up records.

CREATE TABLE `crm_follow_up` (
    `id`          BIGINT        NOT NULL,
    `tenant_id`   BIGINT        NOT NULL DEFAULT 1,
    `customer_id` BIGINT        NOT NULL,
    `contact_id`  BIGINT        NULL,
    `type`        VARCHAR(20)   NULL,
    `content`     VARCHAR(2000) NOT NULL,
    `next_time`   DATETIME(3)   NULL,
    `owner_id`    BIGINT        NULL,
    `dept_id`     BIGINT        NULL,
    `created_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)   NULL,
    `version`     INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_follow_customer` (`tenant_id`, `customer_id`),
    KEY `idx_follow_owner_next` (`tenant_id`, `owner_id`, `next_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_dict_type` (`id`, `tenant_id`, `type`, `name`, `status`, `remark`) VALUES
(308, 1, 'followup_type', '跟进方式', 1, 'M1-02');

INSERT INTO `sys_dict_item` (`id`, `tenant_id`, `type`, `label`, `value`, `sort`, `color`, `status`) VALUES
(480, 1, 'followup_type', '电话', 'PHONE',  1, NULL, 1),
(481, 1, 'followup_type', '拜访', 'VISIT',  2, NULL, 1),
(482, 1, 'followup_type', '微信', 'WECHAT', 3, NULL, 1),
(483, 1, 'followup_type', '邮件', 'EMAIL',  4, NULL, 1),
(484, 1, 'followup_type', '其他', 'OTHER',  5, NULL, 1);

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(2110, 1, 2000, 'crm_followup',         '跟进记录', 'C', '/crm/follow-up', 'view.crm_followup', NULL, 'crm:followup:query',  'carbon:user-activity', 2, 1, 1, 0, 1),
(2220, 1, 2110, 'crm_followup_query',   '查询',     'F', '',              '',                  NULL, 'crm:followup:query',  NULL, 1, 0, 0, 0, 1),
(2221, 1, 2110, 'crm_followup_create',  '新增',     'F', '',              '',                  NULL, 'crm:followup:create', NULL, 2, 0, 0, 0, 1),
(2222, 1, 2110, 'crm_followup_update',  '修改',     'F', '',              '',                  NULL, 'crm:followup:update', NULL, 3, 0, 0, 0, 1),
(2223, 1, 2110, 'crm_followup_delete',  '删除',     'F', '',              '',                  NULL, 'crm:followup:delete', NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 4)
  AND m.`id` IN (2110, 2220, 2221, 2222, 2223);
