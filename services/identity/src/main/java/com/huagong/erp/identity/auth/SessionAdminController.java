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
    private final SessionKickService kickService;
    private final InternalTokenGuard tokenGuard;

    public SessionAdminController(SessionRegistryService sessions,
                                  SessionKickService kickService,
                                  InternalTokenGuard tokenGuard) {
        this.sessions = sessions;
        this.kickService = kickService;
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
        boolean kicked = kickService.kick(tenantId, sessionId, null, "internal",
                null, null);
        return ResponseEntity.ok(ApiResult.success(kicked));
    }

    @PostMapping("/kick-user")
    public ResponseEntity<?> kickUser(
            @RequestParam long tenantId,
            @RequestParam long userId,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return unauthorized();
        }
        int kicked = kickService.kickUser(tenantId, userId, null, "internal",
                null, null);
        return ResponseEntity.ok(ApiResult.success(kicked));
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
