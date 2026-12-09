package com.huagong.erp.common.tenant;

import com.huagong.erp.common.api.BizException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns the SHARED pool, the server-level admin pool and one pool per SCHEMA
 * tenant. The service's single {@link javax.sql.DataSource} bean is a routing
 * proxy on top of this factory, so Spring transactions stay per-tenant.
 */
public class TenantDataSourceFactory {

    private final ServiceTenantProperties properties;
    private final Map<String, HikariDataSource> tenantPools = new ConcurrentHashMap<>();
    private HikariDataSource shared;
    private HikariDataSource server;

    public TenantDataSourceFactory(ServiceTenantProperties properties) {
        this.properties = properties;
    }

    public DataSource currentDataSource() {
        TenantContext.TenantIdentity identity = TenantContext.require();
        if (identity.isShared()) {
            return sharedDataSource();
        }
        if (identity.isSchema() || identity.isDatabase()) {
            // MySQL treats a database and a schema as the same object; both
            // isolation modes use one physical database per tenant.
            return schemaDataSource(properties.schemaName(identity.tenantId()));
        }
        throw BizException.conflict("未知租户隔离模式: " + identity.isolationMode());
    }

    public DataSource sharedDataSource() {
        if (shared == null) {
            synchronized (this) {
                if (shared == null) {
                    shared = pool("shared",
                            properties.sharedUrl(),
                            properties.sharedUsername(),
                            properties.sharedPassword(),
                            properties.maxPoolSize());
                }
            }
        }
        return shared;
    }

    /**
     * Server-level connection without a default database, used for CREATE /
     * DROP DATABASE and schema snapshots (tenant credentials).
     */
    public DataSource serverDataSource() {
        if (server == null) {
            synchronized (this) {
                if (server == null) {
                    server = pool("tenant-admin", properties.serverUrl(),
                            properties.username(), properties.password(), 2);
                }
            }
        }
        return server;
    }

    public DataSource schemaDataSource(String schemaName) {
        validateSchema(schemaName);
        return tenantPools.computeIfAbsent(schemaName, name -> pool("tenant-" + name,
                properties.tenantUrl(name), properties.username(), properties.password(),
                properties.maxPoolSize()));
    }

    public void evict(String schemaName) {
        if (schemaName == null) {
            return;
        }
        HikariDataSource pool = tenantPools.remove(schemaName);
        if (pool != null) {
            pool.close();
        }
    }

    public ServiceTenantProperties properties() {
        return properties;
    }

    @PreDestroy
    public void close() {
        tenantPools.values().forEach(HikariDataSource::close);
        tenantPools.clear();
        if (shared != null) {
            shared.close();
            shared = null;
        }
        if (server != null) {
            server.close();
            server = null;
        }
    }

    private static HikariDataSource pool(String name, String url, String username,
                                         String password, int maxPoolSize) {
        HikariConfig config = new HikariConfig();
        config.setPoolName(name);
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(0);
        config.setInitializationFailTimeout(-1);
        config.setConnectionTimeout(10_000);
        config.setValidationTimeout(5_000);
        return new HikariDataSource(config);
    }

    public static void validateSchema(String schemaName) {
        if (schemaName == null || !schemaName.matches("[A-Za-z0-9_]+")) {
            throw new IllegalStateException("invalid schema name: " + schemaName);
        }
    }
}
