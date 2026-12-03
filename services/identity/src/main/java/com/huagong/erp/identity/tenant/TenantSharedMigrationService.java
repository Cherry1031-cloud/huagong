package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.TenantDataSourceRegistry;
import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import com.huagong.erp.identity.auth.AuthException;
import org.flywaydb.core.api.MigrationVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * Migrates a SHARED tenant's rows into a dedicated schema.
 *
 * <p>Flow: pre-check (dry-run) → pause tenant → create schema → Flyway →
 * purge migration seed rows → copy every tenant-scoped table with
 * {@code tenant_id = ?} → verify row counts and DECIMAL sums → switch
 * {@code isolation_mode/db_name}. Any failure before the switch drops the
 * target schema and restores SHARED; the shared rows are never modified.</p>
 *
 * <p>The copy uses the tenant database account and a cross-schema
 * {@code INSERT ... SELECT}. That account therefore needs SELECT on the shared
 * schema for the duration of the migration; this is a controlled migration
 * operation, not a runtime JOIN.</p>
 */
@Service
public class TenantSharedMigrationService {

    private static final Logger log = LoggerFactory.getLogger(TenantSharedMigrationService.class);

    /** Platform billing/control tables stay in the control plane. */
    private static final Set<String> EXCLUDED_TABLES = Set.of(
            "sys_tenant_bill", "sys_tenant_payment_order", "sys_dunning_message",
            "sys_tenant_migration");

    private static final List<String> KEY_TABLES = List.of(
            "sys_user", "sys_role", "sys_menu", "sys_user_role",
            "crm_customer", "sal_contract", "fin_voucher", "fin_invoice", "inv_inventory");

    private final TenantRepository tenants;
    private final TenantMigrationLedger ledger;
    private final TenantSchemaAdmin schemaAdmin;
    private final TenantSchemaMigrator migrator;
    private final TenantServerJdbc serverJdbc;
    private final TenantDataSourceRegistry registry;
    private final TenantMigrationProperties properties;
    private final JdbcTemplate controlPlane;
    private final ConcurrentHashMap<Long, ReentrantLock> locks = new ConcurrentHashMap<>();

    public TenantSharedMigrationService(TenantRepository tenants,
                                        TenantMigrationLedger ledger,
                                        TenantSchemaAdmin schemaAdmin,
                                        TenantSchemaMigrator migrator,
                                        TenantServerJdbc serverJdbc,
                                        TenantDataSourceRegistry registry,
                                        TenantMigrationProperties properties,
                                        JdbcTemplate controlPlane) {
        this.tenants = tenants;
        this.ledger = ledger;
        this.schemaAdmin = schemaAdmin;
        this.migrator = migrator;
        this.serverJdbc = serverJdbc;
        this.registry = registry;
        this.properties = properties;
        this.controlPlane = controlPlane;
    }

    public SharedMigrationReport dryRun(String code) {
        requireSharedEnabled();
        TenantDescriptor tenant = requireSharedTenant(code);
        long started = System.currentTimeMillis();
        Analysis analysis = analyze(tenant);
        return report(tenant, analysis, true, null, started);
    }

    public SharedMigrationReport apply(String code) {
        requireSharedEnabled();
        requireApplyEnabled();
        TenantDescriptor initial = requireSharedTenant(code);
        long started = System.currentTimeMillis();
        ReentrantLock lock = locks.computeIfAbsent(initial.id(), ignored -> new ReentrantLock());
        lock.lock();
        try {
            TenantDescriptor tenant = requireSharedTenant(code);
            Analysis analysis = analyze(tenant);
            if (!analysis.errors.isEmpty()) {
                throw new TenantProvisioningException("shared-precheck",
                        "预检未通过，未执行迁移: " + analysis.errors.get(0), null);
            }

            int previousStatus = tenant.status();
            String targetSchema = analysis.targetSchema;
            ledger.markRunning(tenant.id(), tenant.code(), targetSchema, analysis.latestVersion);

            boolean created = false;
            boolean switched = false;
            try {
                tenants.updateStatus(tenant.id(), 0);
                // Re-read source stats after pausing so validation compares
                // the copy against a quiet source.
                analysis = refreshStats(analysis, tenant.id());

                registry.evict(targetSchema);
                if (schemaAdmin.schemaExists(targetSchema)) {
                    schemaAdmin.dropSchema(targetSchema);
                }
                schemaAdmin.createSchema(targetSchema);
                created = true;

                TenantSchemaMigrator.MigrationOutcome outcome = migrator.migrate(targetSchema);
                schemaAdmin.purgeData(targetSchema);
                copyTables(analysis, tenant.id());
                List<TableMigrationCheck> checks = validateCopied(analysis, tenant.id());

                int updated = tenants.switchToSchema(tenant.id(), targetSchema, previousStatus);
                if (updated != 1) {
                    throw new IllegalStateException("控制面切换影响行数异常: " + updated);
                }
                switched = true;
                ledger.markSuccess(tenant.id(), outcome.version(), analysis.latestVersion);
                log.info("tenant {} migrated from shared schema to {}", tenant.code(), targetSchema);
                return report(tenant, analysis, false, checks, started);
            } catch (RuntimeException ex) {
                if (switched) {
                    log.error("tenant {} switched to {} but post-switch bookkeeping failed",
                            tenant.code(), targetSchema, ex);
                    throw new TenantProvisioningException("shared-migration",
                            "迁移已切换但台账记录失败，请人工核对", ex);
                }
                rollback(tenant, targetSchema, created, previousStatus, ex);
                throw new TenantProvisioningException("shared-migration",
                        "存量迁移失败，已回滚到 SHARED（" + tenant.code() + "）", ex);
            }
        } finally {
            lock.unlock();
        }
    }

    private void rollback(TenantDescriptor tenant, String targetSchema, boolean created,
                          int previousStatus, RuntimeException cause) {
        log.error("shared migration failed for tenant {}, rolling back schema {}",
                tenant.code(), targetSchema, cause);
        registry.evict(targetSchema);
        if (created) {
            try {
                schemaAdmin.dropSchema(targetSchema);
            } catch (RuntimeException dropFailure) {
                log.error("failed to drop schema {} during rollback", targetSchema, dropFailure);
            }
        }
        try {
            tenants.restoreShared(tenant.id(), previousStatus);
        } catch (RuntimeException restoreFailure) {
            log.error("failed to restore SHARED isolation for tenant {}", tenant.code(), restoreFailure);
        }
        try {
            ledger.markFailed(tenant.id(), tenant.code(), targetSchema, cause.getMessage(), 0);
        } catch (RuntimeException ledgerFailure) {
            log.error("failed to record migration failure for tenant {}", tenant.code(), ledgerFailure);
        }
    }

    private void copyTables(Analysis analysis, long tenantId) {
        Set<String> targetTables = new HashSet<>(tableNames(analysis.targetSchema));
        for (String table : analysis.tables) {
            if (!targetTables.contains(table)) {
                throw new IllegalStateException("目标 Schema 缺少表: " + table);
            }
            TableStat expected = analysis.stats.get(table);
            int copied = copyTable(analysis.sourceSchema, analysis.targetSchema, table, tenantId);
            if (expected != null && copied != expected.rows) {
                throw new IllegalStateException("表 " + table + " 复制行数不一致: 期望 "
                        + expected.rows + "，实际 " + copied);
            }
        }
    }

    private int copyTable(String sourceSchema, String targetSchema, String table, long tenantId) {
        List<String> sourceColumns = columns(sourceSchema, table);
        Map<String, ColumnMeta> targetMeta = columnMeta(targetSchema, table);
        for (String column : sourceColumns) {
            if (!targetMeta.containsKey(column)) {
                throw new IllegalStateException("表 " + table + " 的源列在目标 Schema 中不存在: " + column);
            }
        }
        for (Map.Entry<String, ColumnMeta> entry : targetMeta.entrySet()) {
            if (sourceColumns.contains(entry.getKey())) {
                continue;
            }
            ColumnMeta meta = entry.getValue();
            if (!meta.nullable && meta.defaultValue == null && !meta.autoIncrement) {
                throw new IllegalStateException("目标表 " + table + " 的非空列没有源数据: "
                        + entry.getKey());
            }
        }

        String columnList = sourceColumns.stream()
                .map(column -> "`" + column + "`")
                .collect(Collectors.joining(", "));
        String sql = "INSERT INTO `" + targetSchema + "`.`" + table + "` (" + columnList + ") "
                + "SELECT " + columnList + " FROM `" + sourceSchema + "`.`" + table
                + "` WHERE tenant_id = ?";
        return serverJdbc.jdbc().update(sql, tenantId);
    }

    private List<TableMigrationCheck> validateCopied(Analysis analysis, long tenantId) {
        List<TableMigrationCheck> checks = new ArrayList<>();
        List<String> mismatches = new ArrayList<>();
        for (String table : analysis.tables) {
            TableStat source = analysis.stats.get(table);
            TableStat target = readStat(analysis.targetSchema, table, tenantId);
            boolean rowsOk = source == null || source.rows == target.rows;
            boolean amountOk = source == null || source.amount.compareTo(target.amount) == 0;
            boolean ok = rowsOk && amountOk;
            checks.add(new TableMigrationCheck(table,
                    source == null ? 0 : source.rows, target.rows,
                    source == null ? BigDecimal.ZERO : source.amount, target.amount, ok));
            if (!ok) {
                mismatches.add(table + "(行 " + (source == null ? 0 : source.rows) + "/" + target.rows
                        + "，金额 " + (source == null ? BigDecimal.ZERO : source.amount)
                        + "/" + target.amount + ")");
            }
        }
        if (!mismatches.isEmpty()) {
            throw new IllegalStateException("行数/金额校验失败: "
                    + String.join("; ", mismatches.subList(0, Math.min(5, mismatches.size()))));
        }
        return checks;
    }

    private Analysis analyze(TenantDescriptor tenant) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        String sourceSchema;
        try {
            sourceSchema = sourceSchema();
        } catch (RuntimeException ex) {
            sourceSchema = null;
            errors.add(ex.getMessage());
        }
        String targetSchema = TenantSchemaNames.forTenant(tenant.id());
        String sourceVersion = null;
        String latestVersion = null;
        List<String> tables = List.of();
        Map<String, TableStat> stats = new LinkedHashMap<>();
        long totalRows = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;

        if (sourceSchema != null) {
            try {
                TenantSchemaMigrator.SchemaState state = migrator.inspect(sourceSchema);
                sourceVersion = state.currentVersion();
                latestVersion = state.latestVersion();
                if (sourceVersion == null) {
                    errors.add("源库没有 Flyway 迁移历史");
                } else if (latestVersion != null && compareVersions(sourceVersion, latestVersion) < 0) {
                    warnings.add("源库迁移版本 " + sourceVersion + " 落后于最新版本 "
                            + latestVersion + "，目标 Schema 将先升级到最新");
                }
            } catch (RuntimeException ex) {
                errors.add("无法读取源库迁移历史，请确认账号有 SELECT 权限: " + ex.getMessage());
            }

            try {
                tables = tenantTables(sourceSchema);
                for (String table : tables) {
                    TableStat stat = readStat(sourceSchema, table, tenant.id());
                    stats.put(table, stat);
                    totalRows += stat.rows;
                    totalAmount = totalAmount.add(stat.amount);
                }
            } catch (RuntimeException ex) {
                errors.add("读取源库表失败: " + ex.getMessage());
            }

            for (String key : KEY_TABLES) {
                if (!tables.contains(key)) {
                    warnings.add("关键表不存在: " + key);
                }
            }
            TableStat users = stats.get("sys_user");
            if (users != null && users.rows == 0) {
                errors.add("共享库中该租户没有用户数据");
            }

            try {
                if (schemaAdmin.schemaExists(targetSchema)) {
                    warnings.add("目标 Schema 已存在，执行迁移时会先删除: " + targetSchema);
                }
            } catch (RuntimeException ex) {
                errors.add("无法检查目标 Schema: " + ex.getMessage());
            }
        }

        return new Analysis(sourceSchema, targetSchema, sourceVersion, latestVersion,
                List.copyOf(tables), stats, new LinkedHashSet<>(warnings), errors,
                totalRows, totalAmount);
    }

    private Analysis refreshStats(Analysis analysis, long tenantId) {
        Map<String, TableStat> stats = new LinkedHashMap<>();
        long totalRows = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (String table : analysis.tables) {
            TableStat stat = readStat(analysis.sourceSchema, table, tenantId);
            stats.put(table, stat);
            totalRows += stat.rows;
            totalAmount = totalAmount.add(stat.amount);
        }
        return new Analysis(analysis.sourceSchema, analysis.targetSchema,
                analysis.sourceVersion, analysis.latestVersion, analysis.tables,
                stats, analysis.warnings, analysis.errors, totalRows, totalAmount);
    }

    private SharedMigrationReport report(TenantDescriptor tenant, Analysis analysis, boolean dryRun,
                                         List<TableMigrationCheck> targetChecks, long started) {
        boolean success = analysis.errors.isEmpty();
        List<TableMigrationCheck> checks = targetChecks != null
                ? targetChecks
                : analysis.tables.stream()
                .map(table -> {
                    TableStat stat = analysis.stats.get(table);
                    return new TableMigrationCheck(table,
                            stat == null ? 0 : stat.rows, null,
                            stat == null ? BigDecimal.ZERO : stat.amount, null, success);
                })
                .toList();
        Long targetRows = null;
        BigDecimal targetAmount = null;
        if (targetChecks != null) {
            targetRows = targetChecks.stream().mapToLong(TableMigrationCheck::targetRows).sum();
            targetAmount = targetChecks.stream()
                    .map(TableMigrationCheck::targetAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        String message;
        if (!success) {
            message = "预检未通过: " + analysis.errors.get(0);
        } else if (dryRun) {
            message = "预检通过，未执行迁移";
        } else {
            message = "迁移完成";
        }
        return new SharedMigrationReport(
                tenant.code(), tenant.id(), analysis.sourceSchema, analysis.targetSchema,
                dryRun, success, message, analysis.sourceVersion, analysis.latestVersion,
                analysis.tables.size(), analysis.totalRows, targetRows,
                analysis.totalAmount, targetAmount, checks,
                List.copyOf(analysis.warnings), List.copyOf(analysis.errors),
                System.currentTimeMillis() - started);
    }

    private TableStat readStat(String schema, String table, long tenantId) {
        requireIdentifier(schema);
        requireIdentifier(table);
        List<String> decimals = decimalColumns(schema, table);
        String sum = decimals.isEmpty()
                ? "0"
                : decimals.stream()
                .map(column -> "COALESCE(SUM(CAST(`" + column + "` AS DECIMAL(38,6))), 0)")
                .collect(Collectors.joining(" + "));
        String sql = "SELECT COUNT(*) AS row_count, (" + sum + ") AS amount_total FROM `"
                + schema + "`.`" + table + "` WHERE tenant_id = ?";
        return serverJdbc.jdbc().queryForObject(sql, (rs, rowNum) -> {
            BigDecimal amount = rs.getBigDecimal("amount_total");
            return new TableStat(rs.getLong("row_count"),
                    amount == null ? BigDecimal.ZERO : amount);
        }, tenantId);
    }

    private List<String> tenantTables(String schema) {
        requireIdentifier(schema);
        List<String> tables = serverJdbc.jdbc().queryForList("""
                SELECT t.table_name
                FROM information_schema.tables t
                WHERE t.table_schema = ? AND t.table_type = 'BASE TABLE'
                  AND EXISTS (
                      SELECT 1 FROM information_schema.columns c
                      WHERE c.table_schema = t.table_schema
                        AND c.table_name = t.table_name
                        AND c.column_name = 'tenant_id')
                ORDER BY t.table_name
                """, String.class, schema);
        return tables.stream()
                .filter(table -> !EXCLUDED_TABLES.contains(table))
                .toList();
    }

    private List<String> tableNames(String schema) {
        requireIdentifier(schema);
        return serverJdbc.jdbc().queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = ? AND table_type = 'BASE TABLE'
                """, String.class, schema);
    }

    private List<String> columns(String schema, String table) {
        requireIdentifier(schema);
        requireIdentifier(table);
        List<String> columns = serverJdbc.jdbc().queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = ? AND table_name = ?
                ORDER BY ordinal_position
                """, String.class, schema, table);
        columns.forEach(TenantSharedMigrationService::requireIdentifier);
        return columns;
    }

    private Map<String, ColumnMeta> columnMeta(String schema, String table) {
        requireIdentifier(schema);
        requireIdentifier(table);
        Map<String, ColumnMeta> result = new LinkedHashMap<>();
        serverJdbc.jdbc().query("""
                SELECT column_name, is_nullable, column_default, extra
                FROM information_schema.columns
                WHERE table_schema = ? AND table_name = ?
                ORDER BY ordinal_position
                """, rs -> {
            String name = rs.getString("column_name");
            requireIdentifier(name);
            result.put(name, new ColumnMeta(
                    "YES".equalsIgnoreCase(rs.getString("is_nullable")),
                    rs.getString("column_default"),
                    rs.getString("extra") != null
                            && rs.getString("extra").toLowerCase().contains("auto_increment")));
        }, schema, table);
        return result;
    }

    private List<String> decimalColumns(String schema, String table) {
        requireIdentifier(schema);
        requireIdentifier(table);
        List<String> columns = serverJdbc.jdbc().queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = ? AND table_name = ? AND data_type = 'decimal'
                ORDER BY ordinal_position
                """, String.class, schema, table);
        columns.forEach(TenantSharedMigrationService::requireIdentifier);
        return columns;
    }

    private String sourceSchema() {
        String schema = properties.hasSourceSchema()
                ? properties.sourceSchema()
                : controlPlane.queryForObject("SELECT DATABASE()", String.class);
        if (schema == null || !TenantSchemaNames.isIdentifier(schema)) {
            throw new IllegalStateException("无法确定共享库 Schema 名称");
        }
        return schema;
    }

    private TenantDescriptor requireSharedTenant(String code) {
        TenantDescriptor tenant = tenants.findByCode(code)
                .orElseThrow(() -> AuthException.notFound("租户不存在"));
        if (!"SHARED".equals(tenant.isolationMode())) {
            throw AuthException.conflict("只有 SHARED 租户支持存量迁移");
        }
        return tenant;
    }

    private void requireSharedEnabled() {
        if (!properties.sharedEnabled()) {
            throw AuthException.forbidden("存量租户迁移未启用");
        }
    }

    private void requireApplyEnabled() {
        if (!properties.sharedApplyEnabled()) {
            throw AuthException.forbidden("存量租户迁移实际执行未启用，仅允许 dry-run");
        }
    }

    private static int compareVersions(String left, String right) {
        try {
            return MigrationVersion.fromVersion(left).compareTo(MigrationVersion.fromVersion(right));
        } catch (RuntimeException ex) {
            return left.compareTo(right);
        }
    }

    private static void requireIdentifier(String value) {
        if (!TenantSchemaNames.isIdentifier(value)) {
            throw new IllegalStateException("非法的 Schema/表/列标识: " + value);
        }
    }

    private record TableStat(long rows, BigDecimal amount) {
    }

    private record ColumnMeta(boolean nullable, String defaultValue, boolean autoIncrement) {
    }

    private record Analysis(
            String sourceSchema,
            String targetSchema,
            String sourceVersion,
            String latestVersion,
            List<String> tables,
            Map<String, TableStat> stats,
            Set<String> warnings,
            List<String> errors,
            long totalRows,
            BigDecimal totalAmount
    ) {
    }
}
