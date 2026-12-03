package com.huagong.erp.identity.tenant;

/**
 * Runs Flyway against a single tenant schema. Kept behind an interface so
 * provisioning failure handling can be tested without a real migration.
 */
public interface TenantSchemaMigrator {

    MigrationOutcome migrate(String schemaName);

    record MigrationOutcome(String version, int executedMigrations) {
    }
}
