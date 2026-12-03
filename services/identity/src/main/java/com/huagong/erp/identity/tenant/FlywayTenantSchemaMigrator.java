package com.huagong.erp.identity.tenant;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Executes the shared migration set against an individual tenant schema.
 * Migrations are copied into this service's classpath at build time; they are
 * the same files the monolith uses until services own their own tables.
 */
@Component
public class FlywayTenantSchemaMigrator implements TenantSchemaMigrator {

    private static final Logger log = LoggerFactory.getLogger(FlywayTenantSchemaMigrator.class);

    private final TenantDbProperties dbProperties;
    private final TenantProvisioningProperties provisioning;

    public FlywayTenantSchemaMigrator(TenantDbProperties dbProperties,
                                      TenantProvisioningProperties provisioning) {
        this.dbProperties = dbProperties;
        this.provisioning = provisioning;
    }

    @Override
    public MigrationOutcome migrate(String schemaName) {
        Flyway flyway = flyway(schemaName);
        MigrateResult result = flyway.migrate();
        MigrationInfo current = flyway.info().current();
        String version = current == null || current.getVersion() == null
                ? null : current.getVersion().getVersion();
        log.info("tenant schema {} migrated to version {} ({} migrations executed)",
                schemaName, version, result.migrationsExecuted);
        return new MigrationOutcome(version, result.migrationsExecuted);
    }

    @Override
    public SchemaState inspect(String schemaName) {
        Flyway flyway = flyway(schemaName);
        MigrationInfo current = flyway.info().current();
        MigrationInfo[] pending = flyway.info().pending();
        MigrationInfo[] all = flyway.info().all();
        String latest = null;
        MigrationVersion latestVersion = null;
        int failed = 0;
        for (MigrationInfo info : all) {
            if (info.getState() != null && info.getState().isFailed()) {
                failed++;
            }
            if (info.getVersion() != null
                    && (latestVersion == null || info.getVersion().compareTo(latestVersion) > 0)) {
                latestVersion = info.getVersion();
                latest = info.getVersion().getVersion();
            }
        }
        String currentVersion = current == null || current.getVersion() == null
                ? null : current.getVersion().getVersion();
        return new SchemaState(currentVersion, latest, pending.length, failed);
    }

    @Override
    public void repair(String schemaName) {
        flyway(schemaName).repair();
        log.info("repaired flyway history for tenant schema {}", schemaName);
    }

    private Flyway flyway(String schemaName) {
        return Flyway.configure()
                .dataSource(dbProperties.jdbcUrl(schemaName),
                        dbProperties.username(), dbProperties.password())
                .locations(provisioning.locationList().toArray(String[]::new))
                .baselineOnMigrate(false)
                .cleanDisabled(true)
                .validateMigrationNaming(true)
                .failOnMissingLocations(true)
                .load();
    }
}
