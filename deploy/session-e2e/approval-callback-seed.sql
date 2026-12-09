-- Load only when approval-service V1–V4 tables exist (approval E2E stack).
-- Kept out of seed.sql so the standard stack does not depend on appr_* tables.
SET NAMES utf8mb4;

INSERT INTO `appr_decision_callback`
(`id`, `tenant_id`, `instance_id`, `biz_type`, `biz_id`, `biz_no`, `approved`,
 `comment`, `payload`, `status`, `attempts`, `next_attempt_at`, `last_error`)
VALUES (990001, 2, 990001, 'E2E_CALLBACK', 990001, 'E2E-CB-FAILED', 1,
 'seed', '{}', 'FAILED', 20, DATE_ADD(NOW(3), INTERVAL 1 DAY), 'simulated callback failure')
ON DUPLICATE KEY UPDATE `status` = 'FAILED', `attempts` = 20,
 `next_attempt_at` = DATE_ADD(NOW(3), INTERVAL 1 DAY), `last_error` = 'simulated callback failure';
