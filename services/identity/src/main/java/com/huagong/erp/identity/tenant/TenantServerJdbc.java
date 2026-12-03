package com.huagong.erp.identity.tenant;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Server-level JdbcTemplate using the tenant database credentials. Used for
 * CREATE/DROP DATABASE and cross-schema copies so the control-plane account
 * does not need instance-level DDL rights.
 *
 * <p>Pool creation is lazy: contexts that never provision a tenant (for
 * example the H2 login tests) must not open a connection at startup.</p>
 */
@Component
public class TenantServerJdbc {

    private final TenantDbProperties properties;
    private HikariDataSource dataSource;
    private JdbcTemplate jdbc;

    public TenantServerJdbc(TenantDbProperties properties) {
        this.properties = properties;
    }

    public synchronized JdbcTemplate jdbc() {
        if (jdbc == null) {
            HikariConfig config = new HikariConfig();
            config.setPoolName("tenant-admin");
            config.setJdbcUrl(properties.serverJdbcUrl());
            config.setUsername(properties.username());
            config.setPassword(properties.password());
            config.setMaximumPoolSize(2);
            config.setMinimumIdle(0);
            config.setInitializationFailTimeout(-1);
            config.setConnectionTimeout(10_000);
            dataSource = new HikariDataSource(config);
            jdbc = new JdbcTemplate(dataSource);
        }
        return jdbc;
    }

    @PreDestroy
    public synchronized void close() {
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
            jdbc = null;
        }
    }
}
