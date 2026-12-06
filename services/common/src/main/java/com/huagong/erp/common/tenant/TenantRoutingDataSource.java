package com.huagong.erp.common.tenant;

import org.springframework.jdbc.datasource.AbstractDataSource;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * The service's single DataSource. Every connection is resolved from the
 * current TenantContext, so a Spring transaction belongs to exactly one
 * tenant.
 */
public class TenantRoutingDataSource extends AbstractDataSource {

    private final TenantDataSourceFactory factory;

    public TenantRoutingDataSource(TenantDataSourceFactory factory) {
        this.factory = factory;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return factory.currentDataSource().getConnection();
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return factory.currentDataSource().getConnection(username, password);
    }
}
