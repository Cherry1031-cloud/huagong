package com.huagong.erp.identity.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Authorization for the public session-management API. The JWT is parsed
 * again here; request headers are never trusted. Platform admin is the R_SUPER
 * role in tenant 1; a tenant admin is R_SUPER in any other tenant.
 */
@Service
public class SessionAuthorizationService {

    public static final long PLATFORM_TENANT_ID = 1L;
    public static final String SUPER_ROLE = "R_SUPER";

    private final JwtTokenService jwt;
    private final TokenRevocationService revocation;
    private final SessionRegistryService sessions;

    public SessionAuthorizationService(JwtTokenService jwt,
                                       TokenRevocationService revocation,
                                       SessionRegistryService sessions) {
        this.jwt = jwt;
        this.revocation = revocation;
        this.sessions = sessions;
    }

    public Actor resolveActor(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw AuthException.unauthorized("未登录");
        }
        Claims claims;
        try {
            claims = jwt.parse(authorization.substring(7));
        } catch (JwtException | IllegalArgumentException ex) {
            throw AuthException.logout();
        }
        if (!JwtTokenService.TYPE_ACCESS.equals(jwt.typeOf(claims))
                || revocation.isRevoked(claims.getId())) {
            throw AuthException.logout();
        }
        long tenantId = jwt.tenantIdOf(claims);
        if (tenantId <= 0) {
            throw AuthException.logout();
        }
        String sessionId = jwt.sessionIdOf(claims);
        if (sessionId != null && sessions.find(tenantId, sessionId).isEmpty()) {
            throw AuthException.logout();
        }
        long userId;
        try {
            userId = Long.parseLong(claims.getSubject());
        } catch (RuntimeException ex) {
            throw AuthException.logout();
        }
        return new Actor(tenantId, userId, jwt.rolesOf(claims), sessionId);
    }

    public boolean canListSessions(Actor actor) {
        return isSuper(actor);
    }

    public boolean canKickTenant(Actor actor, Long tenantId) {
        if (!isSuper(actor)) {
            return false;
        }
        if (actor.tenantId() == PLATFORM_TENANT_ID) {
            return true;
        }
        return tenantId == null || tenantId == actor.tenantId();
    }

    public boolean canKickUser(Actor actor, long tenantId, long userId) {
        return canKickTenant(actor, tenantId);
    }

    /**
     * Tenant scope always comes from the JWT; a tenant admin supplying another
     * tenant id is silently constrained to its own tenant.
     */
    public long resolveTenant(Actor actor, Long requestedTenantId) {
        if (actor.tenantId() == PLATFORM_TENANT_ID) {
            return requestedTenantId == null ? PLATFORM_TENANT_ID : requestedTenantId;
        }
        return actor.tenantId();
    }

    public boolean isPlatformAdmin(Actor actor) {
        return actor.tenantId() == PLATFORM_TENANT_ID && isSuper(actor);
    }

    private boolean isSuper(Actor actor) {
        return actor.roles() != null && actor.roles().contains(SUPER_ROLE);
    }

    public record Actor(long tenantId, long userId, List<String> roles, String sessionId) {
    }
}
