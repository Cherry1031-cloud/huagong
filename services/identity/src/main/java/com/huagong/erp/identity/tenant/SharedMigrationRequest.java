package com.huagong.erp.identity.tenant;

/**
 * {@code dryRun} defaults to true when omitted or null. Actual migration also
 * requires {@code identity.migration.shared-apply-enabled=true}.
 */
public record SharedMigrationRequest(Boolean dryRun) {

    public boolean dryRunOrDefault() {
        return dryRun == null || dryRun;
    }
}
