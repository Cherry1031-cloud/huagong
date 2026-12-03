package com.huagong.erp.identity.tenant;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

/**
 * Tenant schema lifecycle settings. Disabled by default so the monolith keeps
 * creating SHARED tenants until ops flips the switch.
 */
@ConfigurationProperties(prefix = "identity.provisioning")
public record TenantProvisioningProperties(
        boolean enabled,
        String migrationLocations,
        int backupRetentionDays
) {

    public TenantProvisioningProperties {
        migrationLocations = migrationLocations == null || migrationLocations.isBlank()
                ? "classpath:db/tenant-migration" : migrationLocations;
        backupRetentionDays = backupRetentionDays <= 0 ? 7 : backupRetentionDays;
    }

    public List<String> locationList() {
        return Arrays.stream(migrationLocations.split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .toList();
    }
}
