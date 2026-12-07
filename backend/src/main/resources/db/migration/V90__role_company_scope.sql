-- Role-level company scope.
-- A role with no rows is unrestricted: the user's own company grants
-- (sys_user_company) decide. When every role assigned to a user carries at
-- least one row, the user's effective companies are the intersection of the
-- user grants and the union of those role rows (see CompanyService).

CREATE TABLE `sys_role_company` (
    `tenant_id`  BIGINT NOT NULL,
    `role_id`    BIGINT NOT NULL,
    `company_id` BIGINT NOT NULL,
    PRIMARY KEY (`role_id`, `company_id`),
    KEY `idx_role_company_tenant` (`tenant_id`, `company_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
