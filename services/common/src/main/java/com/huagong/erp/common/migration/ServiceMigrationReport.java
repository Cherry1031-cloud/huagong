package com.huagong.erp.common.migration;

public record ServiceMigrationReport(
        long tenantId,
        String schema,
        boolean dryRun,
        boolean success,
        boolean schemaExisted,
        String currentVersion,
        String latestVersion,
        int pendingMigrations,
        int failedMigrations,
        int executedMigrations,
        String backup,
        String message
) {
}
