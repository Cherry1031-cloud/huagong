package com.huagong.erp.common.migration;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.common.tenant.TenantDataSourceFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * Per-service tenant schema lifecycle: dry-run status, apply with a
 * pre-upgrade backup, schema snapshots and restore.
 */
public class ServiceMigrationService {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final String BAK = "__bak_";
    private static final String SAFETY = "__safety_";

    private final TenantDataSourceFactory factory;
    private final ServiceSchemaAdmin admin;
    private final ServiceSchemaMigrator migrator;
    private final ServiceMigrationProperties properties;

    public ServiceMigrationService(TenantDataSourceFactory factory, ServiceSchemaAdmin admin,
                                   ServiceSchemaMigrator migrator,
                                   ServiceMigrationProperties properties) {
        this.factory = factory;
        this.admin = admin;
        this.migrator = migrator;
        this.properties = properties;
    }

    public ServiceMigrationReport status(long tenantId, String isolation) {
        requireSchema(isolation);
        String schema = factory.properties().schemaName(tenantId);
        if (!admin.exists(schema)) {
            return new ServiceMigrationReport(tenantId, schema, true, true, false,
                    null, null, -1, 0, 0, null, "Schema 尚未创建");
        }
        ServiceSchemaMigrator.SchemaState state = migrator.inspect(schema);
        return new ServiceMigrationReport(tenantId, schema, true, true, true,
                state.currentVersion(), state.latestVersion(), state.pendingMigrations(),
                state.failedMigrations(), 0, null, "已是最新状态");
    }

    public ServiceMigrationReport upgrade(long tenantId, String isolation, boolean apply,
                                          boolean repair) {
        requireEnabled();
        requireSchema(isolation);
        String schema = factory.properties().schemaName(tenantId);
        if (!apply) {
            if (!admin.exists(schema)) {
                return new ServiceMigrationReport(tenantId, schema, true, true, false,
                        null, null, -1, 0, 0, null, "dry-run：Schema 尚未创建");
            }
            ServiceSchemaMigrator.SchemaState state = migrator.inspect(schema);
            return new ServiceMigrationReport(tenantId, schema, true, true, true,
                    state.currentVersion(), state.latestVersion(), state.pendingMigrations(),
                    state.failedMigrations(), 0, null, "dry-run：未执行迁移");
        }
        if (!properties.applyEnabled()) {
            throw BizException.forbidden("服务级租户迁移执行未启用");
        }

        boolean existed = admin.exists(schema);
        String backup = null;
        if (existed && properties.backupBeforeUpgrade()) {
            backup = backup(tenantId);
        }
        try {
            if (!existed) {
                admin.createSchema(schema);
            }
            if (repair) {
                migrator.repair(schema);
            }
            ServiceSchemaMigrator.SchemaState before = migrator.inspect(schema);
            ServiceSchemaMigrator.MigrationOutcome outcome = migrator.migrate(schema);
            return new ServiceMigrationReport(tenantId, schema, false, true, existed,
                    outcome.version(), before.latestVersion(), 0, 0,
                    outcome.executedMigrations(), backup, "迁移完成");
        } catch (RuntimeException ex) {
            if (backup != null) {
                try {
                    restoreFrom(tenantId, schema, backup);
                } catch (RuntimeException restoreFailure) {
                    throw new IllegalStateException(
                            "迁移失败且回滚失败，请人工恢复: " + backup, restoreFailure);
                }
            } else if (!existed) {
                admin.dropSchema(schema);
            }
            throw new IllegalStateException("迁移失败" + (backup == null ? "" : "，已回滚"), ex);
        }
    }

    public String backup(long tenantId) {
        requireEnabled();
        String schema = factory.properties().schemaName(tenantId);
        if (!admin.exists(schema)) {
            throw BizException.conflict("Schema 不存在: " + schema);
        }
        String target = schema + BAK + STAMP.format(LocalDateTime.now());
        admin.copySchema(schema, target);
        cleanup(schema);
        return target;
    }

    public List<String> backups(long tenantId) {
        requireEnabled();
        String schema = factory.properties().schemaName(tenantId);
        return admin.schemas().stream()
                .filter(name -> name.startsWith(schema + BAK))
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    public void restore(long tenantId, String backup) {
        requireEnabled();
        String schema = factory.properties().schemaName(tenantId);
        if (backup == null || !backup.startsWith(schema + BAK)) {
            throw BizException.badRequest("备份不属于该租户服务 Schema");
        }
        if (!admin.exists(backup)) {
            throw BizException.badRequest("备份不存在");
        }
        factory.evict(schema);
        String safety = schema + SAFETY + STAMP.format(LocalDateTime.now());
        admin.copySchema(schema, safety);
        try {
            restoreFrom(tenantId, schema, backup);
        } catch (RuntimeException ex) {
            try {
                restoreFrom(tenantId, schema, safety);
            } catch (RuntimeException recoveryFailure) {
                throw new IllegalStateException(
                        "恢复失败且 safety 回滚失败，请人工处理: " + safety, recoveryFailure);
            }
            throw new IllegalStateException("恢复失败，已回滚到恢复前状态", ex);
        } finally {
            factory.evict(schema);
        }
        admin.dropSchema(safety);
    }

    private void restoreFrom(long tenantId, String schema, String backup) {
        factory.evict(schema);
        admin.dropSchema(schema);
        admin.createSchema(schema);
        admin.copyTablesInto(backup, schema);
    }

    private void cleanup(String schema) {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(properties.backupRetentionDays());
        for (String name : admin.schemas()) {
            if (!name.startsWith(schema + BAK)) {
                continue;
            }
            try {
                LocalDateTime created = LocalDateTime.parse(name.substring(name.lastIndexOf(BAK)
                        + BAK.length()), STAMP);
                if (created.isBefore(cutoff)) {
                    admin.dropSchema(name);
                }
            } catch (RuntimeException ignored) {
                // Unknown suffix: leave it for manual cleanup.
            }
        }
    }

    private void requireEnabled() {
        if (!properties.enabled()) {
            throw BizException.forbidden("服务级租户迁移未启用");
        }
    }

    private void requireSchema(String isolation) {
        if (!TenantContext.SCHEMA.equalsIgnoreCase(isolation)) {
            throw BizException.conflict("只有 SCHEMA 租户支持服务级 Schema 迁移");
        }
    }
}
