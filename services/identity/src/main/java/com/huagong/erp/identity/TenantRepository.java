package com.huagong.erp.identity;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Reads the control-plane tenant directory. Never joins tenant schemas.
 */
@Repository
public class TenantRepository {

    private static final RowMapper<TenantDescriptor> MAPPER = (rs, rowNum) -> new TenantDescriptor(
            rs.getLong("id"),
            rs.getString("code"),
            rs.getString("name"),
            rs.getInt("status"),
            rs.getString("isolation_mode"),
            rs.getString("db_name"),
            getNullableInt(rs, "require_mfa"),
            toLocalDate(rs.getObject("expire_at"))
    );

    private final JdbcTemplate jdbc;

    public TenantRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<TenantDescriptor> findByCode(String code) {
        List<TenantDescriptor> rows = jdbc.query("""
                SELECT id, code, name, status, isolation_mode, db_name, require_mfa, expire_at
                FROM sys_tenant
                WHERE code = ? AND deleted_at IS NULL
                LIMIT 1
                """, MAPPER, code);
        return rows.stream().findFirst();
    }

    public Optional<TenantDescriptor> findById(long id) {
        List<TenantDescriptor> rows = jdbc.query("""
                SELECT id, code, name, status, isolation_mode, db_name, require_mfa, expire_at
                FROM sys_tenant
                WHERE id = ? AND deleted_at IS NULL
                LIMIT 1
                """, MAPPER, id);
        return rows.stream().findFirst();
    }

    public List<TenantDescriptor> findAll() {
        return jdbc.query("""
                SELECT id, code, name, status, isolation_mode, db_name, require_mfa, expire_at
                FROM sys_tenant
                WHERE deleted_at IS NULL
                ORDER BY id
                """, MAPPER);
    }

    /**
     * Commit point of a SHARED-to-SCHEMA migration: the control plane starts
     * routing the tenant to its own schema.
     */
    public int switchToSchema(long id, String dbName, int status) {
        return jdbc.update("""
                UPDATE sys_tenant
                SET isolation_mode = 'SCHEMA', db_name = ?, status = ?,
                    updated_at = NOW(3), version = version + 1
                WHERE id = ? AND deleted_at IS NULL
                """, dbName, status, id);
    }

    /**
     * Rolls a failed migration back to the shared schema. The tenant's rows in
     * the shared tables were never touched.
     */
    public int restoreShared(long id, int status) {
        return jdbc.update("""
                UPDATE sys_tenant
                SET isolation_mode = 'SHARED', db_name = NULL, status = ?,
                    updated_at = NOW(3), version = version + 1
                WHERE id = ? AND deleted_at IS NULL
                """, status, id);
    }

    public boolean codeExists(String code) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_tenant WHERE code = ?", Integer.class, code);
        return count != null && count > 0;
    }

    /**
     * Inserts the control-plane row in a non-active state. Login rejects
     * non-active tenants, so the tenant is unreachable until provisioning
     * finishes and {@link #activate(long)} runs.
     */
    public void insertProvisioningTenant(long id, String code, String name, String schemaName,
                                         LocalDate expireAt, String remark, String isolationMode) {
        jdbc.update("""
                INSERT INTO sys_tenant
                    (id, code, name, status, isolation_mode, db_name, expire_at, remark,
                     created_at, updated_at, version)
                VALUES (?, ?, ?, 0, ?, ?, ?, ?, NOW(3), NOW(3), 0)
                """, id, code, name, isolationMode, schemaName, expireAt, remark);
    }

    public void activate(long id) {
        jdbc.update("""
                UPDATE sys_tenant
                SET status = 1, updated_at = NOW(3), version = version + 1
                WHERE id = ? AND deleted_at IS NULL
                """, id);
    }

    public void updateStatus(long id, int status) {
        jdbc.update("""
                UPDATE sys_tenant
                SET status = ?, updated_at = NOW(3), version = version + 1
                WHERE id = ? AND deleted_at IS NULL
                """, status, id);
    }

    /**
     * Removes a half-provisioned row. Only rows that never became active are
     * deleted so an operational mistake cannot drop a live tenant.
     */
    public int deleteProvisioningRow(long id) {
        return jdbc.update(
                "DELETE FROM sys_tenant WHERE id = ? AND status = 0", id);
    }

    public boolean isProvisioning(long id) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_tenant WHERE id = ? AND status = 0 AND deleted_at IS NULL",
                Integer.class, id);
        return count != null && count > 0;
    }

    private static Integer getNullableInt(java.sql.ResultSet rs, String column) {
        try {
            int value = rs.getInt(column);
            return rs.wasNull() ? null : value;
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return null;
    }
}
