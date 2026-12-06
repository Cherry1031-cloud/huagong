package com.huagong.erp.identity.auth;

import com.huagong.erp.identity.tenant.InternalTokenGuard;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * Internal online-session administration. Protected by X-Internal-Token.
 * Gateway-side session enforcement is a separate switch; until it is on, a
 * kicked access token remains valid until its normal expiry.
 */
@RestController
@RequestMapping("/internal/sessions")
public class SessionAdminController {

    private final SessionRegistryService sessions;
    private final TokenRevocationService revocation;
    private final InternalTokenGuard tokenGuard;

    public SessionAdminController(SessionRegistryService sessions,
                                  TokenRevocationService revocation,
                                  InternalTokenGuard tokenGuard) {
        this.sessions = sessions;
        this.revocation = revocation;
        this.tokenGuard = tokenGuard;
    }

    @GetMapping
    public ResponseEntity<?> list(
            @RequestParam long tenantId,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        List<SessionView> views = sessions.list(tenantId).stream()
                .map(SessionView::of).toList();
        return ResponseEntity.ok(ApiResult.success(views));
    }

    @PostMapping("/{sessionId}/kick")
    public ResponseEntity<?> kick(
            @PathVariable String sessionId,
            @RequestParam long tenantId,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        SessionRegistryService.SessionRecord session = sessions.find(tenantId, sessionId)
                .orElse(null);
        if (session == null) {
            return ResponseEntity.ok(ApiResult.success(false));
        }
        revokeRefresh(session);
        sessions.delete(tenantId, sessionId);
        return ResponseEntity.ok(ApiResult.success(true));
    }

    @PostMapping("/kick-user")
    public ResponseEntity<?> kickUser(
            @RequestParam long tenantId,
            @RequestParam long userId,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        int kicked = 0;
        for (SessionRegistryService.SessionRecord session : sessions.list(tenantId)) {
            if (session.userId() == userId) {
                revokeRefresh(session);
                sessions.delete(tenantId, session.sessionId());
                kicked++;
            }
        }
        return ResponseEntity.ok(ApiResult.success(kicked));
    }

    private void revokeRefresh(SessionRegistryService.SessionRecord session) {
        if (session.refreshJti() != null && session.expiresAt() != null) {
            revocation.revoke(session.refreshJti(), Date.from(session.expiresAt()));
        }
    }

    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResult.fail(AuthErrorCodes.UNAUTHORIZED, "内部令牌无效"));
    }

    public record SessionView(
            String sessionId, long userId, String username, String ip, String userAgent,
            Instant loginAt, Instant lastSeenAt, Instant expiresAt
    ) {
        static SessionView of(SessionRegistryService.SessionRecord record) {
            return new SessionView(record.sessionId(), record.userId(), record.username(),
                    record.ip(), record.userAgent(), record.loginAt(),
                    record.lastSeenAt(), record.expiresAt());
        }
    }
}
