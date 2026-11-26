-- M12 approval workflow engine.

CREATE TABLE `sys_approval_flow` (
    `id`         BIGINT        NOT NULL,
    `tenant_id`  BIGINT        NOT NULL DEFAULT 1,
    `biz_type`   VARCHAR(40)   NOT NULL,
    `name`       VARCHAR(100)  NOT NULL,
    `min_amount` DECIMAL(18,2) NOT NULL DEFAULT 0,
    `enabled`    TINYINT       NOT NULL DEFAULT 1,
    `remark`     VARCHAR(500)  NULL,
    `created_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3)   NULL,
    `version`    INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_approval_flow_biz` (`tenant_id`, `biz_type`, `enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_approval_flow_step` (
    `id`         BIGINT      NOT NULL,
    `tenant_id`  BIGINT      NOT NULL DEFAULT 1,
    `flow_id`    BIGINT      NOT NULL,
    `step_no`    INT         NOT NULL,
    `role_code`  VARCHAR(50) NOT NULL,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at` DATETIME(3) NULL,
    `version`    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_approval_step_flow` (`tenant_id`, `flow_id`, `step_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_approval_instance` (
    `id`           BIGINT        NOT NULL,
    `tenant_id`    BIGINT        NOT NULL DEFAULT 1,
    `flow_id`      BIGINT        NOT NULL,
    `biz_type`     VARCHAR(40)   NOT NULL,
    `biz_id`       BIGINT        NOT NULL,
    `biz_no`       VARCHAR(50)   NULL,
    `title`        VARCHAR(200)  NOT NULL,
    `amount`       DECIMAL(18,2) NOT NULL DEFAULT 0,
    `applicant_id` BIGINT        NULL,
    `payload`      TEXT          NULL,
    `status`       VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    `current_step` INT           NOT NULL DEFAULT 1,
    `total_steps`  INT           NOT NULL DEFAULT 1,
    `completed_at` DATETIME(3)   NULL,
    `created_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`   DATETIME(3)   NULL,
    `version`      INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_approval_instance_biz` (`tenant_id`, `biz_type`, `biz_id`),
    KEY `idx_approval_instance_status` (`tenant_id`, `status`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `sys_approval_task` (
    `id`          BIGINT       NOT NULL,
    `tenant_id`   BIGINT       NOT NULL DEFAULT 1,
    `instance_id` BIGINT       NOT NULL,
    `step_no`     INT          NOT NULL,
    `role_code`   VARCHAR(50)  NOT NULL,
    `status`      VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    `approver_id` BIGINT       NULL,
    `comment`     VARCHAR(500) NULL,
    `acted_at`    DATETIME(3)  NULL,
    `created_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at`  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    `deleted_at`  DATETIME(3)  NULL,
    `version`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_approval_task_instance` (`tenant_id`, `instance_id`, `step_no`),
    KEY `idx_approval_task_role` (`tenant_id`, `role_code`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_menu`
(`id`, `tenant_id`, `parent_id`, `route_name`, `title`, `type`, `path`, `component`, `redirect`, `permission`, `icon`, `sort`, `visible`, `keep_alive`, `constant`, `status`) VALUES
(8000, 1, 0,    'approval',        '审批中心', 'M', '/approval',        'layout.base',              NULL, NULL,                   'carbon:task', 8, 1, 1, 0, 1),
(8100, 1, 8000, 'approval_center', '待办审批', 'C', '/approval/center', 'view.approval_center',     NULL, 'approval:query',       'carbon:task-complete', 1, 1, 1, 0, 1),
(8200, 1, 8000, 'approval_flow',   '审批流程', 'C', '/approval/flow',   'view.approval_flow',       NULL, 'approval:flow:query',  'carbon:flow', 2, 1, 1, 0, 1),
(8110, 1, 8100, 'approval_query',   '查询', 'F', '', '', NULL, 'approval:query',  NULL, 1, 0, 0, 0, 1),
(8111, 1, 8100, 'approval_approve', '通过', 'F', '', '', NULL, 'approval:act',    NULL, 2, 0, 0, 0, 1),
(8112, 1, 8100, 'approval_reject',  '驳回', 'F', '', '', NULL, 'approval:act',    NULL, 3, 0, 0, 0, 1),
(8210, 1, 8200, 'approval_flow_query',  '查询', 'F', '', '', NULL, 'approval:flow:query',  NULL, 1, 0, 0, 0, 1),
(8211, 1, 8200, 'approval_flow_create', '新增', 'F', '', '', NULL, 'approval:flow:create', NULL, 2, 0, 0, 0, 1),
(8212, 1, 8200, 'approval_flow_update', '修改', 'F', '', '', NULL, 'approval:flow:update', NULL, 3, 0, 0, 0, 1),
(8213, 1, 8200, 'approval_flow_delete', '删除', 'F', '', '', NULL, 'approval:flow:delete', NULL, 4, 0, 0, 0, 1);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2, 3, 5, 6, 7)
  AND m.`id` IN (8000, 8100, 8110, 8111, 8112);

INSERT INTO `sys_role_menu` (`tenant_id`, `role_id`, `menu_id`)
SELECT 1, r.`id`, m.`id`
FROM `sys_role` r
CROSS JOIN `sys_menu` m
WHERE r.`id` IN (1, 2)
  AND m.`id` IN (8200, 8210, 8211, 8212, 8213);
