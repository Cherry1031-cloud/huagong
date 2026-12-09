package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.TenantDataSourceRegistry;
import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import com.huagong.erp.identity.auth.AuthException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Per-tenant logical snapshots. A backup is a sibling schema containing a
 * copy of every base table; restore drops and rebuilds the tenant schema from
 * that copy. SHARED tenants are refused because they must be backed up with
 * the control-plane database as a whole.
 *
 * <p>Restore always takes a safety snapshot first. If the restore fails, the
 * safety snapshot is reapplied; if that also fails the tenant is marked
 * inactive so it cannot serve half-restored data.</p>
 */
@Service
public class TenantSchemaBackupService {

    private static final Logger log = LoggerFactory.getLogger(TenantSchemaBackupService.class);

    private final TenantProvisioningProperties properties;
    private final TenantRepository tenants;
    private final TenantSchemaAdmin schemaAdmin;
    private final TenantDataSourceRegistry registry;
    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public TenantSchemaBackupService(TenantProvisioningProperties properties,
                                     TenantRepository tenants,
                                     TenantSchemaAdmin schemaAdmin,
                                     TenantDataSourceRegistry registry) {
        this.properties = properties;
        this.tenants = tenants;
        this.schemaAdmin = schemaAdmin;
        this.registry = registry;
    }

    public TenantBackupView backup(String code) {
        requireEnabled();
        TenantDescriptor tenant = requireSchemaTenant(code);
        ReentrantLock lock = lockFor(tenant.dbName());
        lock.lock();
        try {
            if (!schemaAdmin.schemaExists(tenant.dbName())) {
                throw AuthException.conflict("租户 Schema 不存在: " + tenant.dbName());
            }
            String target = TenantSchemaNames.backupFor(tenant.dbName(), LocalDateTime.now());
            schemaAdmin.copySchema(tenant.dbName(), target);
            cleanupExpiredBackups(tenant.dbName());
            log.info("tenant {} backed up to {}", code, target);
            return new TenantBackupView(target, TenantSchemaNames.backupTimestamp(target),
                    schemaAdmin.tableCount(target));
        } catch (AuthException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new TenantProvisioningException("backup",
                    "租户备份失败（" + tenant.code() + "）", ex);
        } finally {
            lock.unlock();
        }
    }

    public List<TenantBackupView> list(String code) {
        requireEnabled();
        TenantDescriptor tenant = requireSchemaTenant(code);
        return listSchemas().stream()
                .filter(name -> TenantSchemaNames.isBackupOf(name, tenant.dbName()))
                .sorted(Comparator.reverseOrder())
                .map(name -> new TenantBackupView(name, TenantSchemaNames.backupTimestamp(name),
                        schemaAdmin.tableCount(name)))
                .toList();
    }

    public TenantBackupView restore(String code, String backupSchema) {
        requireEnabled();
        TenantDescriptor tenant = requireSchemaTenant(code);
        String tenantSchema = tenant.dbName();
        if (!TenantSchemaNames.isBackupOf(backupSchema, tenantSchema)) {
            throw AuthException.badRequest("备份 Schema 不属于该租户");
        }
        if (!schemaAdmin.schemaExists(backupSchema)) {
            throw AuthException.badRequest("备份 Schema 不存在");
        }

        ReentrantLock lock = lockFor(tenantSchema);
        lock.lock();
        try {
            // Close pooled connections before dropping the database.
            registry.evict(tenantSchema);

            String safety = TenantSchemaNames.safetyFor(tenantSchema, LocalDateTime.now());
            try {
                schemaAdmin.copySchema(tenantSchema, safety);
            } catch (RuntimeException ex) {
                throw new TenantProvisioningException("restore-safety",
                        "恢复前快照失败，未修改租户数据", ex);
            }

            // Pause the tenant while its schema is being replaced.
            tenants.updateStatus(tenant.id(), 0);

            boolean restored = false;
            try {
                schemaAdmin.dropSchema(tenantSchema);
                schemaAdmin.createSchema(tenantSchema);
                schemaAdmin.copyTablesInto(backupSchema, tenantSchema);
                restored = true;
            } catch (RuntimeException ex) {
                log.error("restore of {} from {} failed, reapplying safety snapshot {}",
                        tenantSchema, backupSchema, safety, ex);
                boolean recovered = reapplySafety(tenantSchema, safety);
                if (recovered) {
                    tenants.updateStatus(tenant.id(), 1);
                } else {
                    log.error("tenant {} marked inactive after failed restore", code);
                }
                throw new TenantProvisioningException("restore",
                        recovered ? "恢复失败，已回滚到恢复前状态" : "恢复失败且回滚失败，租户已停用", ex);
            } finally {
                registry.evict(tenantSchema);
                if (restored) {
                    dropQuietly(safety);
                } else {
                    // Keep the safety snapshot for manual recovery.
                    log.warn("safety snapshot retained for manual recovery: {}", safety);
                }
            }
            tenants.updateStatus(tenant.id(), 1);
            log.info("tenant {} restored from {}", code, backupSchema);
            return new TenantBackupView(backupSchema,
                    TenantSchemaNames.backupTimestamp(backupSchema),
                    schemaAdmin.tableCount(tenantSchema));
        } catch (AuthException | TenantProvisioningException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new TenantProvisioningException("restore",
                    "租户恢复失败（" + tenant.code() + "）", ex);
        } finally {
            lock.unlock();
        }
    }

    private boolean reapplySafety(String tenantSchema, String safety) {
        try {
            schemaAdmin.dropSchema(tenantSchema);
            schemaAdmin.createSchema(tenantSchema);
            schemaAdmin.copyTablesInto(safety, tenantSchema);
            log.warn("tenant schema {} recovered from safety snapshot {}", tenantSchema, safety);
            return true;
        } catch (RuntimeException ex) {
            log.error("failed to recover tenant schema {} from safety snapshot {}",
                    tenantSchema, safety, ex);
            return false;
        }
    }

    private void cleanupExpiredBackups(String tenantSchema) {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(properties.backupRetentionDays());
        for (String schema : listSchemas()) {
            if (!TenantSchemaNames.isBackupOf(schema, tenantSchema)) {
                continue;
            }
            LocalDateTime createdAt = TenantSchemaNames.backupTimestamp(schema);
            if (createdAt != null && createdAt.isBefore(cutoff)) {
                dropQuietly(schema);
            }
        }
    }

    private List<String> listSchemas() {
        return schemaAdmin.listSchemas();
    }

    private void dropQuietly(String schema) {
        try {
            schemaAdmin.dropSchema(schema);
        } catch (RuntimeException ex) {
            log.warn("failed to drop schema {}: {}", schema, ex.getMessage());
        }
    }

    private TenantDescriptor requireSchemaTenant(String code) {
        TenantDescriptor tenant = tenants.findByCode(code)
                .orElseThrow(() -> AuthException.notFound("租户不存在"));
        if (!isIndependent(tenant.isolationMode())
                || tenant.dbName() == null || tenant.dbName().isBlank()) {
            throw AuthException.conflict("只有 SCHEMA/DATABASE 隔离的租户支持按租户备份/恢复");
        }
        return tenant;
    }

    private boolean isIndependent(String mode) {
        return "SCHEMA".equals(mode) || "DATABASE".equals(mode);
    }

    private void requireEnabled() {
        if (!properties.enabled()) {
            throw AuthException.forbidden("租户 Schema 运维未启用");
        }
    }

    private ReentrantLock lockFor(String schema) {
        return locks.computeIfAbsent(schema, ignored -> new ReentrantLock());
    }
}
