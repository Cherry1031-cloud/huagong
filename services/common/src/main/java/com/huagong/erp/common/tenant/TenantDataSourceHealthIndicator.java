package com.huagong.erp.common.tenant;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

import java.sql.Connection;

/**
 * Actuator cannot validate a routing DataSource without tenant headers, so
 * this indicator probes the SHARED pool instead.
 */
public class TenantDataSourceHealthIndicator implements HealthIndicator {

    private final TenantDataSourceFactory factory;

    public TenantDataSourceHealthIndicator(TenantDataSourceFactory factory) {
        this.factory = factory;
    }

    @Override
    public Health health() {
        try (Connection connection = factory.sharedDataSource().getConnection()) {
            boolean valid = connection.isValid(2);
            return valid ? Health.up().build() : Health.down().build();
        } catch (Exception ex) {
            return Health.down(ex).build();
        }
    }
}
