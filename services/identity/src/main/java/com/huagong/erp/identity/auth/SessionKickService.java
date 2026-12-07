package com.huagong.erp.identity.auth;

import org.springframework.stereotype.Service;

import java.util.Date;

/** Deletes sessions, revokes the matching refresh JTI and writes an audit row. */
@Service
public class SessionKickService {

    private final SessionRegistryService sessions;
    private final TokenRevocationService revocation;
    private final SessionAuditService audit;

    public SessionKickService(SessionRegistryService sessions,
                              TokenRevocationService revocation,
                              SessionAuditService audit) {
        this.sessions = sessions;
        this.revocation = revocation;
        this.audit = audit;
    }

    public boolean kick(long tenantId, String sessionId, Long operatorId,
                        String reason, String ip, String userAgent) {
        return kick(tenantId, sessionId, operatorId, reason, ip, userAgent,
                SessionAuditService.KICK);
    }

    public int kickUser(long tenantId, long userId, Long operatorId,
                        String reason, String ip, String userAgent) {
        int kicked = 0;
        for (SessionRegistryService.SessionRecord session : sessions.list(tenantId)) {
            if (session.userId() == userId) {
                kick(tenantId, session.sessionId(), operatorId, reason, ip, userAgent,
                        SessionAuditService.KICK_USER);
                kicked++;
            }
        }
        return kicked;
    }

    private boolean kick(long tenantId, String sessionId, Long operatorId,
                         String reason, String ip, String userAgent, String action) {
        SessionRegistryService.SessionRecord session =
                sessions.find(tenantId, sessionId).orElse(null);
        if (session == null) {
            return false;
        }
        if (session.refreshJti() != null && session.expiresAt() != null) {
            revocation.revoke(session.refreshJti(), Date.from(session.expiresAt()));
        }
        sessions.delete(tenantId, sessionId);
        audit.record(tenantId, sessionId, session.userId(), action,
                operatorId, reason, ip, userAgent);
        return true;
    }
}
