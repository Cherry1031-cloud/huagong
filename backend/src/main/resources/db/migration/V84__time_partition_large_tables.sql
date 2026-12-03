-- Time-based partitions for append-only tables. Tenant isolation is handled by
-- schema-per-tenant; these partitions are for retention and query pruning.

ALTER TABLE `sys_login_log`
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (`id`, `created_at`);

ALTER TABLE `sys_login_log`
    PARTITION BY RANGE COLUMNS(`created_at`) (
        PARTITION p_history VALUES LESS THAN ('2026-01-01 00:00:00'),
        PARTITION p2026 VALUES LESS THAN ('2027-01-01 00:00:00'),
        PARTITION p2027 VALUES LESS THAN ('2028-01-01 00:00:00'),
        PARTITION pmax VALUES LESS THAN (MAXVALUE)
    );

ALTER TABLE `sys_audit_log`
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (`id`, `created_at`);

ALTER TABLE `sys_audit_log`
    PARTITION BY RANGE COLUMNS(`created_at`) (
        PARTITION p_history VALUES LESS THAN ('2026-01-01 00:00:00'),
        PARTITION p2026 VALUES LESS THAN ('2027-01-01 00:00:00'),
        PARTITION p2027 VALUES LESS THAN ('2028-01-01 00:00:00'),
        PARTITION pmax VALUES LESS THAN (MAXVALUE)
    );

ALTER TABLE `inv_inventory_transaction`
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (`id`, `occurred_at`);

ALTER TABLE `inv_inventory_transaction`
    PARTITION BY RANGE COLUMNS(`occurred_at`) (
        PARTITION p_history VALUES LESS THAN ('2026-01-01 00:00:00'),
        PARTITION p2026 VALUES LESS THAN ('2027-01-01 00:00:00'),
        PARTITION p2027 VALUES LESS THAN ('2028-01-01 00:00:00'),
        PARTITION pmax VALUES LESS THAN (MAXVALUE)
    );
