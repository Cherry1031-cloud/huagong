package com.huagong.erp.identity.tenant;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Switches for schema upgrades and SHARED-to-SCHEMA migration. Every switch
 * defaults to false; the migration tool only runs a dry-run until both the
 * feature switch and the apply switch are enabled explicitly.
 */
@ConfigurationProperties(prefix = "identity.migration")
public record TenantMigrationProperties(
        boolean upgradeEnabled,
        boolean sharedEnabled,
        boolean sharedApplyEnabled,
        String sourceSchema
) {

    public TenantMigrationProperties {
        sourceSchema = sourceSchema == null ? "" : sourceSchema.trim();
    }

    public boolean hasSourceSchema() {
        return !sourceSchema.isBlank();
    }
}
