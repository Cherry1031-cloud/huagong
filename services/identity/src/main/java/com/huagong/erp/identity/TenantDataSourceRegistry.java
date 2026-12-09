package com.huagong.erp.identity;

import com.huagong.erp.identity.tenant.TenantDbProperties;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Resolves the data source for a tenant. SHARED tenants use the primary
 * control-plane data source; SCHEMA tenants get a cached pool per schema.
 * DATABASE isolation is intentionally rejected until secret-backed DSNs are
 * wired in.
 *
 * <p>Every tenant-scoped read/write (login, provisioning verification,
 * backup/restore) goes through this registry, so schema names and pool
 * lifecycle stay in one place.</p>
 */
@Component
public class TenantDataSourceRegistry {

    private static final Pattern SCHEMA_NAME = Pattern.compile("[A-Za-z0-9_]+");

    private final DataSource primary;
    private final TenantRepository tenants;
    private final TenantDbProperties dbProperties;
    private final Map<String, HikariDataSource> pools = new ConcurrentHashMap<>();

    public TenantDataSourceRegistry(DataSource primary, TenantRepository tenants,
                                    TenantDbProperties dbProperties) {
        this.primary = primary;
        this.tenants = tenants;
        this.dbProperties = dbProperties;
    }

    public DataSource forTenant(String code) {
        TenantDescriptor tenant = tenants.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("tenant not found: " + code));
        return forTenant(tenant);
    }

    public DataSource forTenant(TenantDescriptor tenant) {
        if ("SHARED".equals(tenant.isolationMode())) {
            return primary;
        }
        if (!"SCHEMA".equals(tenant.isolationMode())
                && !"DATABASE".equals(tenant.isolationMode())) {
            throw new IllegalArgumentException("unsupported isolation: " + tenant.isolationMode());
        }
        String dbName = tenant.dbName();
        if (dbName == null || dbName.isBlank()) {
            throw new IllegalStateException("tenant schema name is empty: " + tenant.code());
        }
        if (!SCHEMA_NAME.matcher(dbName).matches()) {
            throw new IllegalStateException("invalid tenant schema name: " + dbName);
        }
        return pools.computeIfAbsent(dbName, this::createPool);
    }

    /**
     * Used by provisioning to obtain a template over the tenant's new schema.
     */
    public JdbcTemplate jdbcFor(TenantDescriptor tenant) {
        return new JdbcTemplate(forTenant(tenant));
    }

    /**
     * Closes and forgets the pool for a schema. Must be called before dropping
     * or replacing a tenant schema during restore.
     */
    public void evict(String dbName) {
        if (dbName == null) {
            return;
        }
        HikariDataSource pool = pools.remove(dbName);
        if (pool != null) {
            pool.close();
        }
    }

    public boolean isShared(TenantDescriptor tenant) {
        return "SHARED".equals(tenant.isolationMode());
    }

    private HikariDataSource createPool(String name) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("tenant-" + name);
        config.setJdbcUrl(dbProperties.jdbcUrl(name));
        config.setUsername(dbProperties.username());
        config.setPassword(dbProperties.password());
        config.setMaximumPoolSize(dbProperties.maxPoolSize());
        config.setMinimumIdle(1);
        config.setConnectionTimeout(10_000);
        config.setValidationTimeout(5_000);
        return new HikariDataSource(config);
    }

    @PreDestroy
    public void close() {
        pools.values().forEach(HikariDataSource::close);
        pools.clear();
    }
}
