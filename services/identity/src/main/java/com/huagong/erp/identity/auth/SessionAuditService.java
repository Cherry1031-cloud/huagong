package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Session audit in the control database. Never records tokens, refresh JTIs
 * or passwords, and never lets an audit failure break login/logout/kick.
 */
@Service
public class SessionAuditService {

    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILURE = "LOGIN_FAILURE";
    public static final String MFA_SUCCESS = "MFA_SUCCESS";
    public static final String MFA_FAILURE = "MFA_FAILURE";
    public static final String REFRESH = "REFRESH";
    public static final String SESSION_EXPIRED = "SESSION_EXPIRED";
    public static final String LOGOUT = "LOGOUT";
    public static final String KICK = "KICK";
    public static final String KICK_USER = "KICK_USER";

    private static final Logger log = LoggerFactory.getLogger(SessionAuditService.class);

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;
    private final AtomicBoolean ensured = new AtomicBoolean();

    public SessionAuditService(JdbcTemplate jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public void record(long tenantId, String sessionId, Long userId, String action,
                       Long actorId, String reason, String ip, String userAgent) {
        try {
            ensureTable();
            jdbc.update("""
                    INSERT INTO sys_session_audit
                        (id, tenant_id, session_id, user_id, action, actor_id,
                         reason, ip, ua, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, truncate(sessionId, 64), userId, action,
                    actorId, truncate(reason, 500), truncate(ip, 64),
                    truncate(userAgent, 500), LocalDateTime.now());
        } catch (RuntimeException ex) {
            log.error("failed to write session audit action={} tenant={}: {}",
                    action, tenantId, ex.getMessage());
        }
    }

    public int deleteBefore(LocalDateTime cutoff) {
        try {
            ensureTable();
            return jdbc.update("DELETE FROM sys_session_audit WHERE created_at < ?", cutoff);
        } catch (RuntimeException ex) {
            log.error("failed to clean session audit: {}", ex.getMessage());
            return 0;
        }
    }

    private void ensureTable() {
        if (!ensured.compareAndSet(false, true)) {
            return;
        }
        try {
            jdbc.execute("""
                    CREATE TABLE IF NOT EXISTS sys_session_audit (
                        id BIGINT NOT NULL,
                        tenant_id BIGINT NOT NULL,
                        session_id VARCHAR(64) NULL,
                        user_id BIGINT NULL,
                        action VARCHAR(30) NOT NULL,
                        actor_id BIGINT NULL,
                        reason VARCHAR(500) NULL,
                        ip VARCHAR(64) NULL,
                        ua VARCHAR(500) NULL,
                        created_at TIMESTAMP NOT NULL,
                        PRIMARY KEY (id)
                    )
                    """);
            upgradeLegacyColumns();
            createIndex("CREATE INDEX idx_session_audit_tenant_time"
                    + " ON sys_session_audit (tenant_id, created_at)");
            createIndex("CREATE INDEX idx_session_audit_user_time"
                    + " ON sys_session_audit (user_id, created_at)");
        } catch (RuntimeException ex) {
            ensured.set(false);
            throw ex;
        }
    }

    /**
     * The 10n-2d table used operator_id and had no ip/ua. CREATE TABLE IF NOT
     * EXISTS does not add columns, so upgrade an existing table in place.
     */
    private void upgradeLegacyColumns() {
        Set<String> columns = new HashSet<>();
        jdbc.query("SELECT * FROM sys_session_audit WHERE 1 = 0", rs -> {
            java.sql.ResultSetMetaData meta = rs.getMetaData();
            for (int index = 1; index <= meta.getColumnCount(); index++) {
                columns.add(meta.getColumnLabel(index).toLowerCase(Locale.ROOT));
            }
        });
        addColumnIfMissing(columns, "actor_id", "BIGINT NULL");
        addColumnIfMissing(columns, "ip", "VARCHAR(64) NULL");
        addColumnIfMissing(columns, "ua", "VARCHAR(500) NULL");
    }

    private void addColumnIfMissing(Set<String> columns, String name, String definition) {
        if (columns.contains(name)) {
            return;
        }
        try {
            jdbc.execute("ALTER TABLE sys_session_audit ADD COLUMN " + name + " " + definition);
            log.info("upgraded sys_session_audit with column {}", name);
        } catch (RuntimeException ex) {
            log.warn("cannot add sys_session_audit column {}: {}", name, ex.getMessage());
        }
    }

    private void createIndex(String sql) {
        try {
            jdbc.execute(sql);
        } catch (RuntimeException ignored) {
            // Index already exists (or the table predates this schema).
        }
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
