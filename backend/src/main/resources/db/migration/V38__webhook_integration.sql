-- M17-02a enterprise webhook notifications (WeCom / DingTalk / generic).

CREATE TABLE `sys_webhook` (
    `id`          BIGINT        NOT NULL,
    `tenant_id`   BIGINT        NOT NULL DEFAULT 1,
    `name`        VARCHAR(100)  NOT NULL,
    `channel`     VARCHAR(20)   NOT NULL DEFAULT 'GENERIC',
    `webhook_url` VARCHAR(500)  NOT NULL,
    `secret`      VARCHAR(200)  NULL,
    `events`      VARCHAR(500)  NOT NULL DEFAULT 'APPROVAL_PENDING',
    `enabled`     INT           NOT NULL DEFAULT 1,
    `remark`      VARCHAR(500)  NULL,
    `created_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)   NULL,
    `version`     INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(1106, 1, 1000, 'system_webhook', '通知集成', 'C', '/system/webhook', 'view.system_webhook', NULL, 'system:webhook:query', 'carbon:send-alt', 7, 1, 1, 0, 1),
(1116, 1, 1106, 'system_webhook_query',  '查询', 'F', '', '', NULL, 'system:webhook:query',  NULL, 1, 0, 0, 0, 1),
(1117, 1, 1106, 'system_webhook_create', '新增', 'F', '', '', NULL, 'system:webhook:create', NULL, 2, 0, 0, 0, 1),
(1118, 1, 1106, 'system_webhook_update', '修改', 'F', '', '', NULL, 'system:webhook:update', NULL, 3, 0, 0, 0, 1),
(1119, 1, 1106, 'system_webhook_delete', '删除', 'F', '', '', NULL, 'system:webhook:delete', NULL, 4, 0, 0, 0, 1),
(1120, 1, 1106, 'system_webhook_test',   '测试', 'F', '', '', NULL, 'system:webhook:test',   NULL, 5, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2)
  AND m.`id` IN (1106, 1116, 1117, 1118, 1119, 1120);
