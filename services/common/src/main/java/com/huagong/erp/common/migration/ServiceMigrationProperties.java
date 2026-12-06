package com.huagong.erp.common.migration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "service.migration")
public record ServiceMigrationProperties(
        boolean enabled,
        boolean applyEnabled,
        boolean backupBeforeUpgrade,
        int backupRetentionDays,
        String locations
) {

    public ServiceMigrationProperties {
        backupRetentionDays = backupRetentionDays <= 0 ? 7 : backupRetentionDays;
        locations = locations == null || locations.isBlank()
                ? "classpath:db/migration" : locations;
    }

    public List<String> locationList() {
        return Arrays.stream(locations.split(",")).map(String::trim)
                .filter(value -> !value.isBlank()).toList();
    }
}
