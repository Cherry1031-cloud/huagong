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
