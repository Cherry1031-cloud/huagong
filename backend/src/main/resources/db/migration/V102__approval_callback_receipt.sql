-- Idempotency receipts for final-decision callbacks from approval-service.
-- The service delivers at-least-once; a repeated instanceId is acknowledged
-- without republishing the decision event.

CREATE TABLE `sys_approval_callback_receipt` (
    `tenant_id`   BIGINT      NOT NULL,
    `instance_id` BIGINT      NOT NULL,
    `biz_type`    VARCHAR(50) NOT NULL,
    `biz_id`      BIGINT      NULL,
    `received_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`tenant_id`, `instance_id`),
    KEY `idx_callback_receipt_biz` (`tenant_id`, `biz_type`, `biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
