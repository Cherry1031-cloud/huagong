-- Employees can be limited to a subset of the tenant's companies.
-- Existing users keep access to every company to preserve current behaviour.

CREATE TABLE `sys_user_company` (
    `tenant_id`  BIGINT NOT NULL,
    `user_id`    BIGINT NOT NULL,
    `company_id` BIGINT NOT NULL,
    PRIMARY KEY (`user_id`, `company_id`),
    KEY `idx_user_company_tenant` (`tenant_id`, `company_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `sys_user_company` (`tenant_id`, `user_id`, `company_id`)
SELECT u.`tenant_id`, u.`id`, c.`id`
FROM `sys_user` u
JOIN `sys_company` c
  ON c.`tenant_id` = u.`tenant_id`
 AND c.`deleted_at` IS NULL
WHERE u.`deleted_at` IS NULL;
