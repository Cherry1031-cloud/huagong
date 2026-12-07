package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Independent session-expiry scan driven by the Redis expiry ZSET. Claiming is
 * atomic, so multiple replicas never audit the same session twice.
 */
@Component
public class SessionExpiryScanner {

    private static final Logger log = LoggerFactory.getLogger(SessionExpiryScanner.class);

    private final SessionRegistryService sessions;
    private final SessionAuditService audit;
    private final int batchSize;

    public SessionExpiryScanner(SessionRegistryService sessions, SessionAuditService audit) {
        this.sessions = sessions;
        this.audit = audit;
        this.batchSize = 100;
    }

    @Scheduled(fixedDelayString = "${identity.session.expiry-scan-ms:60000}")
    public void scheduled() {
        try {
            scanOnce();
        } catch (RuntimeException ex) {
            log.warn("session expiry scan failed: {}", ex.getMessage());
        }
    }

    public int scanOnce() {
        Instant now = Instant.now();
        List<SessionRegistryService.SessionRecord> due =
                sessions.claimExpired(now, batchSize);
        int expired = 0;
        for (SessionRegistryService.SessionRecord record : due) {
            try {
                if (record.expiresAt().isAfter(now)) {
                    // Refreshed after the member was queued; keep it alive.
                    sessions.recordExpiry(record);
                    continue;
                }
                audit.record(record.tenantId(), record.sessionId(), record.userId(),
                        SessionAuditService.SESSION_EXPIRED, record.userId(),
                        "会话已过期", null, null);
                sessions.delete(record.tenantId(), record.sessionId());
                expired++;
            } catch (RuntimeException ex) {
                // Put it back for a later scan; the delete is idempotent.
                sessions.recordExpiry(record);
                log.warn("failed to process expired session {}: {}",
                        record.sessionId(), ex.getMessage());
            }
        }
        return expired;
    }
}
