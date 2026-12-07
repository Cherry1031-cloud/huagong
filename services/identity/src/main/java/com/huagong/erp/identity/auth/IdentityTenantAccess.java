package com.huagong.erp.identity.auth;

import com.huagong.erp.identity.TenantDataSourceRegistry;
import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import javax.sql.DataSource;
import java.util.function.Supplier;

/** Resolves the tenant data source for identity-owned administration APIs. */
@Service
public class IdentityTenantAccess {

    private final TenantRepository tenants;
    private final TenantDataSourceRegistry registry;

    public IdentityTenantAccess(TenantRepository tenants, TenantDataSourceRegistry registry) {
        this.tenants = tenants;
        this.registry = registry;
    }

    public JdbcTemplate jdbc(long tenantId) {
        return new JdbcTemplate(dataSource(tenantId));
    }

    public <T> T inTransaction(long tenantId, Supplier<T> action) {
        DataSource dataSource = dataSource(tenantId);
        PlatformTransactionManager manager = new DataSourceTransactionManager(dataSource);
        return new TransactionTemplate(manager).execute(status -> action.get());
    }

    private DataSource dataSource(long tenantId) {
        TenantDescriptor tenant = tenants.findById(tenantId)
                .filter(TenantDescriptor::active)
                .orElseThrow(() -> AuthException.forbidden("租户不存在或已停用"));
        return registry.forTenant(tenant);
    }
}
