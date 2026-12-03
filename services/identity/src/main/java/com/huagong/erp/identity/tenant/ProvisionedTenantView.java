package com.huagong.erp.identity.tenant;

/**
 * Result of a successful tenant schema provisioning. Never contains the
 * administrator password.
 */
public record ProvisionedTenantView(
        long id,
        String code,
        String name,
        String isolationMode,
        String dbName,
        String migrationVersion,
        int tables,
        String adminUsername,
        TenantDataSeeder.SeedSummary seed
) {
}
