package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.auth.AuthException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantSchemaNamesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 11, 30, 15, 123_000_000);

    @Test
    void derivesSchemaAndBackupNames() {
        assertThat(TenantSchemaNames.forTenant(42)).isEqualTo("tenant_42");
        assertThat(TenantSchemaNames.isTenantSchema("tenant_42")).isTrue();
        assertThat(TenantSchemaNames.isTenantSchema("tenant_42;DROP")).isFalse();
        assertThat(TenantSchemaNames.isTenantSchema("huagong_erp")).isFalse();

        String backup = TenantSchemaNames.backupFor("tenant_42", NOW);
        assertThat(backup).isEqualTo("tenant_42__bak_20261203113015123");
        assertThat(TenantSchemaNames.isBackupOf(backup, "tenant_42")).isTrue();
        assertThat(TenantSchemaNames.isBackupOf(backup, "tenant_43")).isFalse();
        assertThat(TenantSchemaNames.backupTimestamp(backup)).isEqualTo(NOW);
    }

    @Test
    void rejectsUnsafeIdentifiers() {
        assertThat(TenantSchemaNames.isIdentifier("tenant_1")).isTrue();
        assertThat(TenantSchemaNames.isIdentifier("tenant_1`; DROP DATABASE x")).isFalse();
        assertThat(TenantSchemaNames.isBackupOf("tenant_42__bak_123", "tenant_42")).isFalse();
        assertThat(TenantSchemaNames.backupTimestamp("not-a-backup")).isNull();
    }

    @Test
    void provisioningIsOffByDefault() {
        TenantProvisioningProperties properties =
                new TenantProvisioningProperties(false, null, 0);

        assertThat(properties.enabled()).isFalse();
        assertThat(properties.migrationLocations()).isEqualTo("classpath:db/tenant-migration");
        assertThat(properties.backupRetentionDays()).isEqualTo(7);
        assertThat(properties.locationList()).containsExactly("classpath:db/tenant-migration");
    }

    @Test
    void migrationSwitchesDefaultToOff() {
        TenantMigrationProperties properties =
                new TenantMigrationProperties(false, false, false, null);

        assertThat(properties.upgradeEnabled()).isFalse();
        assertThat(properties.sharedEnabled()).isFalse();
        assertThat(properties.sharedApplyEnabled()).isFalse();
        assertThat(properties.hasSourceSchema()).isFalse();
    }

    @Test
    void provisioningServiceRefusesWhenSwitchIsOff() {
        TenantProvisioningService service = new TenantProvisioningService(
                new TenantProvisioningProperties(false, null, 0),
                null, null, null, null, null, null);

        assertThatThrownBy(() -> service.provision(new ProvisionTenantRequest(
                "acme", "Acme", "acme_admin", "Acme@12345", null, null, null)))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("未启用");
    }

    @Test
    void tenantUrlTemplateRequiresPlaceholder() {
        TenantDbProperties good = new TenantDbProperties(
                "jdbc:mysql://db:3306/%s?useSSL=false", "user", "secret", 3);
        assertThat(good.jdbcUrl("tenant_1")).isEqualTo("jdbc:mysql://db:3306/tenant_1?useSSL=false");
        assertThat(good.maxPoolSize()).isEqualTo(3);

        TenantDbProperties bad = new TenantDbProperties(
                "jdbc:mysql://db:3306/fixed", "user", "secret", 0);
        assertThatThrownBy(() -> bad.jdbcUrl("tenant_1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("%s");
    }
}
