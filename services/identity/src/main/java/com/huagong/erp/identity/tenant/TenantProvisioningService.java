package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.TenantDataSourceRegistry;
import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import com.huagong.erp.identity.auth.AuthException;
import com.huagong.erp.identity.auth.IdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Creates a dedicated schema for a new tenant, runs Flyway, initializes the
 * tenant's reference data and only then marks the tenant active.
 *
 * <p>Failure handling: the schema is dropped, the tenant pool is evicted and
 * the non-active control-plane row is deleted, so a failed attempt leaves no
 * half-provisioned tenant and never touches existing schemas.</p>
 */
@Service
public class TenantProvisioningService {

    private static final Logger log = LoggerFactory.getLogger(TenantProvisioningService.class);

    private final TenantProvisioningProperties properties;
    private final TenantRepository tenants;
    private final TenantSchemaAdmin schemaAdmin;
    private final TenantSchemaMigrator migrator;
    private final TenantDataSeeder seeder;
    private final TenantDataSourceRegistry registry;
    private final IdGenerator idGenerator;
    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public TenantProvisioningService(TenantProvisioningProperties properties,
                                     TenantRepository tenants,
                                     TenantSchemaAdmin schemaAdmin,
                                     TenantSchemaMigrator migrator,
                                     TenantDataSeeder seeder,
                                     TenantDataSourceRegistry registry,
                                     IdGenerator idGenerator) {
        this.properties = properties;
        this.tenants = tenants;
        this.schemaAdmin = schemaAdmin;
        this.migrator = migrator;
        this.seeder = seeder;
        this.registry = registry;
        this.idGenerator = idGenerator;
    }

    public ProvisionedTenantView provision(ProvisionTenantRequest request) {
        if (!properties.enabled()) {
            throw AuthException.forbidden("租户 Schema 开通未启用");
        }
        String code = normalizeCode(request.code());
        String name = request.name().trim();
        String adminUsername = request.adminUsername().trim();
        TenantPasswordPolicy.validate(request.adminPassword());
        if (adminUsername.isEmpty()) {
            throw AuthException.badRequest("管理员账号不能为空");
        }
        if ("default".equals(code)) {
            throw AuthException.conflict("租户编码 default 为平台保留");
        }

        ReentrantLock lock = locks.computeIfAbsent(code, ignored -> new ReentrantLock());
        lock.lock();
        try {
            if (tenants.codeExists(code)) {
                throw AuthException.conflict("租户编码已存在");
            }
            return doProvision(code, name, adminUsername, request.adminPassword(),
                    request.expireAt(), request.remark(),
                    request.isolationMode() == null ? "SCHEMA" : request.isolationMode());
        } finally {
            lock.unlock();
        }
    }

    private ProvisionedTenantView doProvision(String code, String name, String adminUsername,
                                              String adminPassword, LocalDate expireAt,
                                              String remark, String isolationMode) {
        long tenantId = idGenerator.next();
        String schemaName = TenantSchemaNames.forTenant(tenantId);
        String phase = "control-plane";
        boolean rowInserted = false;
        boolean schemaCreated = false;
        boolean activated = false;
        try {
            tenants.insertProvisioningTenant(tenantId, code, name, schemaName, expireAt, remark, isolationMode);
            rowInserted = true;

            phase = "create-schema";
            schemaAdmin.createSchema(schemaName);
            schemaCreated = true;

            phase = "migrate";
            TenantSchemaMigrator.MigrationOutcome migration = migrator.migrate(schemaName);

            phase = "seed";
            schemaAdmin.purgeData(schemaName);
            TenantDescriptor descriptor = new TenantDescriptor(
                    tenantId, code, name, 0, isolationMode, schemaName, 0, expireAt);
            JdbcTemplate tenantJdbc = registry.jdbcFor(descriptor);
            TenantDataSeeder.SeedSummary seed = seeder.seed(
                    tenantId, name, tenantJdbc, adminUsername, adminPassword);

            phase = "verify";
            verify(tenantJdbc, tenantId, adminUsername);

            phase = "activate";
            tenants.activate(tenantId);
            activated = true;

            log.info("tenant {} provisioned in schema {} at migration {}",
                    code, schemaName, migration.version());
            return new ProvisionedTenantView(tenantId, code, name, isolationMode, schemaName,
                    migration.version(), schemaAdmin.tableCount(schemaName), adminUsername, seed);
        } catch (RuntimeException ex) {
            rollback(tenantId, schemaName, rowInserted, schemaCreated, activated, phase, ex);
            if (ex instanceof AuthException authException) {
                throw authException;
            }
            throw new TenantProvisioningException(phase,
                    "租户开通失败，已回滚（阶段: " + phase + "）", ex);
        }
    }

    /**
     * Verification runs against the tenant schema only, after seeding. It is a
     * guard against silently creating an unusable tenant, not a data audit.
     */
    private void verify(JdbcTemplate tenantJdbc, long tenantId, String adminUsername) {
        Integer users = tenantJdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE tenant_id = ?", Integer.class, tenantId);
        if (users == null || users != 1) {
            throw new IllegalStateException("管理员初始化失败");
        }
        Integer admins = tenantJdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id = u.id AND ur.tenant_id = u.tenant_id
                JOIN sys_role r ON r.id = ur.role_id AND r.tenant_id = u.tenant_id
                WHERE u.tenant_id = ? AND u.username = ? AND r.code = 'R_SUPER'
                """, Integer.class, tenantId, adminUsername);
        if (admins == null || admins != 1) {
            throw new IllegalStateException("管理员未绑定 R_SUPER 角色");
        }
        requirePositive(tenantJdbc, tenantId, "sys_menu", "菜单");
        requirePositive(tenantJdbc, tenantId, "sys_role", "角色");
        requirePositive(tenantJdbc, tenantId, "sys_number_rule", "编号规则");
        requirePositive(tenantJdbc, tenantId, "fin_account", "会计科目");
        Integer companies = tenantJdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_company WHERE tenant_id = ?", Integer.class, tenantId);
        if (companies == null || companies != 1) {
            throw new IllegalStateException("默认公司初始化失败");
        }
        Integer platformMenus = tenantJdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_menu WHERE tenant_id = ? AND platform_only = 1",
                Integer.class, tenantId);
        if (platformMenus != null && platformMenus > 0) {
            throw new IllegalStateException("平台专用菜单未过滤");
        }
    }

    private void requirePositive(JdbcTemplate tenantJdbc, long tenantId, String table, String label) {
        Integer count = tenantJdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?", Integer.class, tenantId);
        if (count == null || count == 0) {
            throw new IllegalStateException(label + "初始化失败");
        }
    }

    private void rollback(long tenantId, String schemaName, boolean rowInserted,
                          boolean schemaCreated, boolean activated, String phase, RuntimeException cause) {
        log.error("tenant provisioning failed in phase {} for schema {}: {}",
                phase, schemaName, cause.getMessage());
        registry.evict(schemaName);
        if (activated) {
            // Never drop a schema that already became visible to users.
            return;
        }
        boolean stillPending;
        try {
            stillPending = rowInserted && tenants.isProvisioning(tenantId);
        } catch (RuntimeException statusFailure) {
            log.error("cannot verify provisioning state for tenant {}; keeping schema {}",
                    tenantId, schemaName, statusFailure);
            return;
        }
        if (rowInserted && !stillPending) {
            // Someone activated the row concurrently; never drop live data.
            log.error("tenant {} is no longer provisioning; keeping schema {}", tenantId, schemaName);
            return;
        }
        if (schemaCreated) {
            try {
                schemaAdmin.dropSchema(schemaName);
            } catch (RuntimeException dropFailure) {
                log.error("failed to drop schema {} during rollback", schemaName, dropFailure);
            }
        }
        if (rowInserted && stillPending) {
            try {
                tenants.deleteProvisioningRow(tenantId);
            } catch (RuntimeException deleteFailure) {
                log.error("failed to delete control-plane row {} during rollback", tenantId, deleteFailure);
            }
        }
    }

    private static String normalizeCode(String raw) {
        String code = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (code.isEmpty() || code.length() > 50
                || !code.matches("[a-z0-9][a-z0-9_-]*")) {
            throw AuthException.badRequest("租户编码格式不正确");
        }
        return code;
    }
}
