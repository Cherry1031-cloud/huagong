package com.huagong.erp.identity.tenant;

/**
 * Runs Flyway against a single tenant schema. Kept behind an interface so
 * provisioning and upgrade failure handling can be tested without a real
 * migration.
 */
public interface TenantSchemaMigrator {

    MigrationOutcome migrate(String schemaName);

    /**
     * Reads the schema's current version and the pending migrations without
     * applying anything. Safe for status queries and dry-runs.
     */
    SchemaState inspect(String schemaName);

    /**
     * Removes failed Flyway history entries before a retry. Flyway's repair
     * does not undo partially applied DDL; operators must clean that up.
     */
    void repair(String schemaName);

    record MigrationOutcome(String version, int executedMigrations) {
    }

    record SchemaState(String currentVersion, String latestVersion,
                       int pendingMigrations, int failedMigrations) {
    }
}
