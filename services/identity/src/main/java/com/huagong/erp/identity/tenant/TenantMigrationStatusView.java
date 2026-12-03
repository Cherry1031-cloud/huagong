package com.huagong.erp.identity.tenant;

import java.time.LocalDateTime;

/**
 * Combined ledger + live state for the admin status API.
 */
public record TenantMigrationStatusView(
        long tenantId,
        String code,
        String name,
        String isolationMode,
        String dbName,
        int tenantStatus,
        String ledgerStatus,
        String currentVersion,
        String targetVersion,
        int pendingCount,
        int attempts,
        String lastError,
        boolean pausedByMigration,
        LocalDateTime lastStartedAt,
        LocalDateTime lastFinishedAt,
        String liveVersion,
        Integer livePending,
        Integer liveFailed,
        String liveError
) {
}
