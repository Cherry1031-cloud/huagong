package com.huagong.erp.identity.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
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
 * Public session-management API for administrators. The JWT is parsed here
 * (not trusted from gateway headers) and tenant scope always comes from it.
 */
@RestController
@RequestMapping("/api/v1/system/sessions")
public class SystemSessionController {

    private final SessionAuthorizationService authorization;
    private final SessionRegistryService sessions;
    private final SessionKickService kickService;

    public SystemSessionController(SessionAuthorizationService authorization,
                                   SessionRegistryService sessions,
                                   SessionKickService kickService) {
        this.authorization = authorization;
        this.sessions = sessions;
        this.kickService = kickService;
    }

    @GetMapping
    public ApiResult<SessionPage> list(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "20") int size) {
        SessionAuthorizationService.Actor actor =
                authorization.resolveActor(authorizationHeader);
        if (!authorization.canListSessions(actor)) {
            throw AuthException.forbidden("无权限查看在线用户");
        }
        long scope = authorization.resolveTenant(actor, tenantId);
        int page = Math.max(current, 1);
        int pageSize = Math.min(Math.max(size, 1), 200);
        List<SessionView> all = sessions.list(scope).stream()
                .map(SessionView::of).toList();
        int from = Math.min((page - 1) * pageSize, all.size());
        int to = Math.min(from + pageSize, all.size());
        return ApiResult.success(new SessionPage(
                all.subList(from, to), all.size(), page, pageSize));
    }

    @PostMapping("/{sessionId}/kick")
    public ApiResult<Boolean> kick(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @PathVariable String sessionId,
            @RequestParam(required = false) Long tenantId,
            @RequestParam(required = false) String reason,
            ServerHttpRequest request) {
        SessionAuthorizationService.Actor actor =
                authorization.resolveActor(authorizationHeader);
        if (!authorization.canKickTenant(actor, tenantId)) {
            throw AuthException.forbidden("无权限踢出该租户会话");
        }
        long scope = authorization.resolveTenant(actor, tenantId);
        String detail = reason;
        if (authorization.isPlatformAdmin(actor) && scope != actor.tenantId()
                && (detail == null || detail.isBlank())) {
            detail = "platform admin kick";
        }
        ClientInfo client = ClientInfo.from(request);
        boolean kicked = kickService.kick(scope, sessionId, actor.userId(),
                detail, client.ip(), client.userAgent());
        if (!kicked) {
            throw AuthException.notFound("会话不存在或已失效");
        }
        return ApiResult.success(true);
    }

    @PostMapping("/kick-user")
    public ApiResult<Integer> kickUser(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorizationHeader,
            @RequestParam(required = false) Long tenantId,
            @RequestParam long userId,
            @RequestParam(required = false) String reason,
            ServerHttpRequest request) {
        SessionAuthorizationService.Actor actor =
                authorization.resolveActor(authorizationHeader);
        if (!authorization.canKickUser(actor, tenantId == null ? actor.tenantId() : tenantId,
                userId)) {
            throw AuthException.forbidden("无权限踢出该租户用户");
        }
        long scope = authorization.resolveTenant(actor, tenantId);
        ClientInfo client = ClientInfo.from(request);
        int kicked = kickService.kickUser(scope, userId, actor.userId(),
                reason, client.ip(), client.userAgent());
        return ApiResult.success(kicked);
    }

    public record SessionPage(
            List<SessionView> records, long total, int current, int size
    ) {
    }

    public record SessionView(
            String sessionId, long userId, String username, String ip, String userAgent,
            Instant loginAt, Instant lastSeenAt, Instant expiresAt
    ) {
        static SessionView of(SessionRegistryService.SessionRecord record) {
            return new SessionView(record.sessionId(), record.userId(),
                    record.username(), record.ip(), record.userAgent(),
                    record.loginAt(), record.lastSeenAt(), record.expiresAt());
        }
    }
}
