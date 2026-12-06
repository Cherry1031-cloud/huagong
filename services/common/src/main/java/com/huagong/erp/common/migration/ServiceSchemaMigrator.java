package com.huagong.erp.common.migration;

import com.huagong.erp.common.tenant.ServiceTenantProperties;
import com.huagong.erp.common.tenant.TenantDataSourceFactory;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.output.MigrateResult;

public class ServiceSchemaMigrator {

    private final TenantDataSourceFactory factory;
    private final ServiceMigrationProperties properties;

    public ServiceSchemaMigrator(TenantDataSourceFactory factory,
                                 ServiceMigrationProperties properties) {
        this.factory = factory;
        this.properties = properties;
    }

    public SchemaState inspect(String schema) {
        Flyway flyway = flyway(schema);
        MigrationInfo current = flyway.info().current();
        int pending = flyway.info().pending().length;
        MigrationInfo[] all = flyway.info().all();
        int failed = 0;
        String latest = null;
        MigrationVersion latestVersion = null;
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
        return new SchemaState(currentVersion, latest, pending, failed);
    }

    public MigrationOutcome migrate(String schema) {
        Flyway flyway = flyway(schema);
        MigrateResult result = flyway.migrate();
        MigrationInfo current = flyway.info().current();
        String version = current == null || current.getVersion() == null
                ? null : current.getVersion().getVersion();
        return new MigrationOutcome(version, result.migrationsExecuted);
    }

    public void repair(String schema) {
        flyway(schema).repair();
    }

    private Flyway flyway(String schema) {
        ServiceTenantProperties tenant = factory.properties();
        return Flyway.configure()
                .dataSource(tenant.tenantUrl(schema), tenant.username(), tenant.password())
                .locations(properties.locationList().toArray(String[]::new))
                .baselineOnMigrate(false)
                .cleanDisabled(true)
                .validateMigrationNaming(true)
                .failOnMissingLocations(true)
                .load();
    }

    public record SchemaState(String currentVersion, String latestVersion,
                              int pendingMigrations, int failedMigrations) {
    }

    public record MigrationOutcome(String version, int executedMigrations) {
    }
}
