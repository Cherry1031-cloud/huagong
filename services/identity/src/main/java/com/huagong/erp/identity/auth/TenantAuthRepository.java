package com.huagong.erp.identity.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Tenant-schema queries used by native login. Every statement is scoped by
 * tenant_id so the identical code is safe under SHARED isolation and still
 * correct under SCHEMA isolation.
 */
@Repository
public class TenantAuthRepository {

    private static final RowMapper<UserAccount> USER_MAPPER = (rs, rowNum) -> new UserAccount(
            rs.getLong("id"),
            rs.getLong("tenant_id"),
            rs.getString("username"),
            rs.getString("password_hash"),
            rs.getInt("status")
    );

    private static final RowMapper<MfaAccount> MFA_MAPPER = (rs, rowNum) -> new MfaAccount(
            rs.getLong("id"),
            rs.getLong("user_id"),
            rs.getString("secret"),
            rs.getInt("enabled"),
            rs.getString("recovery_codes")
    );

    public Optional<UserAccount> findUserByUsername(JdbcTemplate jdbc, long tenantId, String username) {
        List<UserAccount> rows = jdbc.query("""
                SELECT id, tenant_id, username, password_hash, status
                FROM sys_user
                WHERE tenant_id = ? AND username = ? AND deleted_at IS NULL
                LIMIT 1
                """, USER_MAPPER, tenantId, username);
        return rows.stream().findFirst();
    }

    public Optional<UserAccount> findUserById(JdbcTemplate jdbc, long tenantId, long userId) {
        List<UserAccount> rows = jdbc.query("""
                SELECT id, tenant_id, username, password_hash, status
                FROM sys_user
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                LIMIT 1
                """, USER_MAPPER, tenantId, userId);
        return rows.stream().findFirst();
    }

    public List<String> findRoleCodes(JdbcTemplate jdbc, long tenantId, long userId) {
        return jdbc.queryForList("""
                SELECT r.code
                FROM sys_role r
                JOIN sys_user_role ur ON ur.role_id = r.id
                WHERE ur.user_id = ?
                  AND r.tenant_id = ?
                  AND r.deleted_at IS NULL
                  AND r.status = 1
                ORDER BY r.sort, r.id
                """, String.class, userId, tenantId);
    }

    public Optional<MfaAccount> findMfa(JdbcTemplate jdbc, long tenantId, long userId) {
        List<MfaAccount> rows = jdbc.query("""
                SELECT id, user_id, secret, enabled, recovery_codes
                FROM sys_user_mfa
                WHERE tenant_id = ? AND user_id = ? AND deleted_at IS NULL
                LIMIT 1
                """, MFA_MAPPER, tenantId, userId);
        return rows.stream().findFirst();
    }

    /**
     * Removes one recovery code only if the stored list has not changed since
     * it was read, so two concurrent logins cannot consume the same code.
     */
    public boolean consumeRecoveryCode(JdbcTemplate jdbc, long mfaId, String expectedCodes, String newCodes) {
        int updated = jdbc.update("""
                UPDATE sys_user_mfa
                SET recovery_codes = ?, updated_at = ?, version = version + 1
                WHERE id = ? AND recovery_codes = ?
                """, newCodes, LocalDateTime.now(), mfaId, expectedCodes);
        return updated == 1;
    }

    public void touchLogin(JdbcTemplate jdbc, long tenantId, long userId, String ip, LocalDateTime at) {
        jdbc.update("""
                UPDATE sys_user
                SET last_login_at = ?, last_login_ip = ?, updated_at = ?, version = version + 1
                WHERE tenant_id = ? AND id = ?
                """, at, ip, at, tenantId, userId);
    }

    public void insertLoginLog(JdbcTemplate jdbc, long id, long tenantId, String username, String ip,
                               String userAgent, boolean success, String message, LocalDateTime at) {
        jdbc.update("""
                INSERT INTO sys_login_log
                    (id, tenant_id, username, ip, ua, success, message, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, username, ip, userAgent, success ? 1 : 0, message, at);
    }

    public record UserAccount(long id, long tenantId, String username, String passwordHash, int status) {
    }

    public record MfaAccount(long id, long userId, String secret, int enabled, String recoveryCodes) {
        public boolean usable() {
            return enabled == 1 && secret != null && !secret.isBlank();
        }
    }
}
