package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Minimal session-kick audit in the control database. Never lets an audit
 * failure break the kick itself.
 */
@Service
public class SessionAuditService {

    private static final Logger log = LoggerFactory.getLogger(SessionAuditService.class);

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;
    private final AtomicBoolean ensured = new AtomicBoolean();

    public SessionAuditService(JdbcTemplate jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public void record(long tenantId, String sessionId, Long userId, String action,
                       Long operatorId, Long operatorTenantId, String reason) {
        try {
            ensureTable();
            jdbc.update("""
                    INSERT INTO sys_session_audit
                        (id, tenant_id, session_id, user_id, action, operator_id,
                         operator_tenant_id, reason, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), tenantId, truncate(sessionId, 64), userId, action,
                    operatorId, operatorTenantId, truncate(reason, 500),
                    LocalDateTime.now());
        } catch (RuntimeException ex) {
            log.error("failed to write session audit action={} session={}: {}",
                    action, sessionId, ex.getMessage());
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
                        session_id VARCHAR(64) NOT NULL,
                        user_id BIGINT NULL,
                        action VARCHAR(20) NOT NULL,
                        operator_id BIGINT NULL,
                        operator_tenant_id BIGINT NULL,
                        reason VARCHAR(500) NULL,
                        created_at TIMESTAMP NOT NULL,
                        PRIMARY KEY (id)
                    )
                    """);
        } catch (RuntimeException ex) {
            ensured.set(false);
            throw ex;
        }
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
