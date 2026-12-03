package com.huagong.erp.identity;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the data source for a tenant. SHARED tenants use the primary
 * control-plane data source; SCHEMA tenants get a cached pool per schema.
 * DATABASE isolation is intentionally rejected until secret-backed DSNs are
 * wired in.
 */
@Component
public class TenantDataSourceRegistry {

    private final DataSource primary;
    private final TenantRepository tenants;
    private final String urlTemplate;
    private final String username;
    private final String password;
    private final Map<String, HikariDataSource> pools = new ConcurrentHashMap<>();

    public TenantDataSourceRegistry(
            DataSource primary,
            TenantRepository tenants,
            @Value("${identity.tenant-db.url-template:jdbc:mysql://localhost:3306/%s?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false}") String urlTemplate,
            @Value("${identity.tenant-db.username:root}") String username,
            @Value("${identity.tenant-db.password:}") String password) {
        this.primary = primary;
        this.tenants = tenants;
        this.urlTemplate = urlTemplate;
        this.username = username;
        this.password = password;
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
        if (!"SCHEMA".equals(tenant.isolationMode())) {
            throw new IllegalArgumentException("DATABASE isolation is not wired yet");
        }
        String dbName = tenant.dbName();
        if (dbName == null || dbName.isBlank()) {
            throw new IllegalStateException("tenant schema name is empty: " + tenant.code());
        }
        return pools.computeIfAbsent(dbName, name -> {
            HikariConfig config = new HikariConfig();
            config.setPoolName("tenant-" + name);
            config.setJdbcUrl(String.format(urlTemplate, name));
            config.setUsername(username);
            config.setPassword(password);
            config.setMaximumPoolSize(5);
            config.setMinimumIdle(1);
            return new HikariDataSource(config);
        });
    }

    @PreDestroy
    public void close() {
        pools.values().forEach(HikariDataSource::close);
        pools.clear();
    }
}
