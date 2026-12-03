package com.huagong.erp.identity.tenant;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Control-plane ledger of per-tenant schema versions and migration state.
 * The table is created on startup when missing; it is intentionally small and
 * never copied into tenant schemas.
 */
@Repository
public class TenantMigrationLedger {

    private static final int ERROR_LIMIT = 1000;

    private static final RowMapper<TenantMigrationRecord> MAPPER = (rs, rowNum) ->
            new TenantMigrationRecord(
                    rs.getLong("tenant_id"),
                    rs.getString("tenant_code"),
                    rs.getString("db_name"),
                    rs.getString("status"),
                    rs.getString("current_version"),
                    rs.getString("target_version"),
                    rs.getInt("pending_count"),
                    rs.getInt("attempts"),
                    rs.getString("last_error"),
                    rs.getInt("paused_by_migration") == 1,
                    toLocalDateTime(rs.getObject("last_started_at")),
                    toLocalDateTime(rs.getObject("last_finished_at")),
                    toLocalDateTime(rs.getObject("updated_at"))
            );

    private final JdbcTemplate jdbc;

    public TenantMigrationLedger(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    public void ensureTable() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS sys_tenant_migration (
                    tenant_id          BIGINT       NOT NULL,
                    tenant_code        VARCHAR(50)  NOT NULL,
                    db_name            VARCHAR(64)  NULL,
                    status             VARCHAR(20)  NOT NULL,
                    current_version    VARCHAR(32)  NULL,
                    target_version     VARCHAR(32)  NULL,
                    pending_count      INT          NOT NULL DEFAULT 0,
                    attempts           INT          NOT NULL DEFAULT 0,
                    last_error         VARCHAR(1000) NULL,
                    paused_by_migration TINYINT     NOT NULL DEFAULT 0,
                    last_started_at    DATETIME     NULL,
                    last_finished_at   DATETIME     NULL,
                    updated_at         DATETIME     NOT NULL,
                    PRIMARY KEY (tenant_id)
                )
                """);
    }

    public Optional<TenantMigrationRecord> find(long tenantId) {
        List<TenantMigrationRecord> rows = jdbc.query("""
                SELECT tenant_id, tenant_code, db_name, status, current_version, target_version,
                       pending_count, attempts, last_error, paused_by_migration,
                       last_started_at, last_finished_at, updated_at
                FROM sys_tenant_migration WHERE tenant_id = ?
                """, MAPPER, tenantId);
        return rows.stream().findFirst();
    }

    public List<TenantMigrationRecord> findAll() {
        return jdbc.query("""
                SELECT tenant_id, tenant_code, db_name, status, current_version, target_version,
                       pending_count, attempts, last_error, paused_by_migration,
                       last_started_at, last_finished_at, updated_at
                FROM sys_tenant_migration ORDER BY tenant_id
                """, MAPPER);
    }

    public TenantMigrationRecord markRunning(long tenantId, String code, String dbName,
                                             String targetVersion) {
        LocalDateTime now = LocalDateTime.now();
        int updated = jdbc.update("""
                UPDATE sys_tenant_migration
                SET tenant_code = ?, db_name = ?, status = ?, target_version = ?,
                    attempts = attempts + 1, last_error = NULL,
                    last_started_at = ?, updated_at = ?
                WHERE tenant_id = ?
                """, code, dbName, TenantMigrationRecord.RUNNING, targetVersion,
                now, now, tenantId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO sys_tenant_migration
                        (tenant_id, tenant_code, db_name, status, target_version, pending_count,
                         attempts, last_error, paused_by_migration, last_started_at,
                         last_finished_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, 0, 1, NULL, 0, ?, NULL, ?)
                    """, tenantId, code, dbName, TenantMigrationRecord.RUNNING,
                    targetVersion, now, now);
        }
        return find(tenantId).orElseThrow();
    }

    public void setTargetVersion(long tenantId, String targetVersion) {
        jdbc.update("""
                UPDATE sys_tenant_migration SET target_version = ?, updated_at = ?
                WHERE tenant_id = ?
                """, targetVersion, LocalDateTime.now(), tenantId);
    }

    public void markSuccess(long tenantId, String currentVersion, String targetVersion) {
        LocalDateTime now = LocalDateTime.now();
        int updated = jdbc.update("""
                UPDATE sys_tenant_migration
                SET status = ?, current_version = ?, target_version = ?, pending_count = 0,
                    last_error = NULL, last_finished_at = ?, updated_at = ?
                WHERE tenant_id = ?
                """, TenantMigrationRecord.SUCCESS, currentVersion, targetVersion, now, now, tenantId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO sys_tenant_migration
                        (tenant_id, tenant_code, db_name, status, current_version, target_version,
                         pending_count, attempts, last_error, paused_by_migration,
                         last_started_at, last_finished_at, updated_at)
                    VALUES (?, '', NULL, ?, ?, ?, 0, 1, NULL, 0, NULL, ?, ?)
                    """, tenantId, TenantMigrationRecord.SUCCESS, currentVersion,
                    targetVersion, now, now);
        }
    }

    public void markFailed(long tenantId, String code, String dbName, String error,
                           int pendingCount) {
        LocalDateTime now = LocalDateTime.now();
        String safeError = truncate(error);
        int updated = jdbc.update("""
                UPDATE sys_tenant_migration
                SET status = ?, pending_count = ?, last_error = ?,
                    last_finished_at = ?, updated_at = ?
                WHERE tenant_id = ?
                """, TenantMigrationRecord.FAILED, pendingCount, safeError, now, now, tenantId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO sys_tenant_migration
                        (tenant_id, tenant_code, db_name, status, pending_count, attempts,
                         last_error, paused_by_migration, last_started_at, last_finished_at,
                         updated_at)
                    VALUES (?, ?, ?, ?, ?, 1, ?, 0, NULL, ?, ?)
                    """, tenantId, code, dbName, TenantMigrationRecord.FAILED,
                    pendingCount, safeError, now, now);
        }
    }

    public void markPaused(long tenantId, boolean paused) {
        jdbc.update("""
                UPDATE sys_tenant_migration SET paused_by_migration = ?, updated_at = ?
                WHERE tenant_id = ?
                """, paused ? 1 : 0, LocalDateTime.now(), tenantId);
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= ERROR_LIMIT ? value : value.substring(0, ERROR_LIMIT);
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        return null;
    }
}
