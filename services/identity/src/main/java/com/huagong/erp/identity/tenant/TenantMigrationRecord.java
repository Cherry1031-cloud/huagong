package com.huagong.erp.identity.tenant;

import java.time.LocalDateTime;

/**
 * Per-tenant migration ledger row. One row per tenant, updated in place.
 */
public record TenantMigrationRecord(
        long tenantId,
        String tenantCode,
        String dbName,
        String status,
        String currentVersion,
        String targetVersion,
        int pendingCount,
        int attempts,
        String lastError,
        boolean pausedByMigration,
        LocalDateTime lastStartedAt,
        LocalDateTime lastFinishedAt,
        LocalDateTime updatedAt
) {

    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
}
