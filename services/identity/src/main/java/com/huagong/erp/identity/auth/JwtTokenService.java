package com.huagong.erp.identity.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Issues and parses HS256 tokens compatible with the gateway and the monolith:
 * same secret, issuer and claim names, so a token minted here is accepted by
 * either during the transition.
 */
@Service
public class JwtTokenService {

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";
    public static final String TYPE_MFA = "mfa";

    private final IdentityProperties.Jwt properties;
    private final SecretKey key;

    public JwtTokenService(IdentityProperties properties) {
        this.properties = properties.jwt();
        byte[] secret = properties.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException("identity.jwt.secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret);
    }

    public String createAccessToken(AuthPrincipal principal) {
        return createAccessToken(principal, null);
    }

    public String createAccessToken(AuthPrincipal principal, String sessionId) {
        return create(principal, TYPE_ACCESS, properties.accessTtl(), null, sessionId);
    }

    public String createRefreshToken(AuthPrincipal principal, boolean rememberMe) {
        return createRefreshToken(principal, rememberMe, null);
    }

    public String createRefreshToken(AuthPrincipal principal, boolean rememberMe,
                                     String sessionId) {
        return create(principal, TYPE_REFRESH,
                rememberMe ? properties.rememberTtl() : properties.refreshTtl(),
                rememberMe, sessionId);
    }

    /**
     * Short-lived token issued after a correct password, before the second
     * factor is verified. It is rejected as an access token.
     */
    public String createMfaToken(AuthPrincipal principal, boolean rememberMe) {
        return create(principal, TYPE_MFA, properties.mfaTtl(), rememberMe, null);
    }

    public Duration refreshTtl(boolean rememberMe) {
        return rememberMe ? properties.rememberTtl() : properties.refreshTtl();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.issuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String typeOf(Claims claims) {
        return claims.get("type", String.class);
    }

    public long tenantIdOf(Claims claims) {
        Object value = claims.get("tenantId");
        return value instanceof Number number ? number.longValue() : -1L;
    }

    public String tenantCodeOf(Claims claims) {
        return claims.get("tenantCode", String.class);
    }

    public String isolationModeOf(Claims claims) {
        return claims.get("isolationMode", String.class);
    }

    public boolean rememberMeOf(Claims claims) {
        return Boolean.TRUE.equals(claims.get("remember", Boolean.class));
    }

    public String sessionIdOf(Claims claims) {
        return claims.get("sid", String.class);
    }

    @SuppressWarnings("unchecked")
    public List<String> rolesOf(Claims claims) {
        Object value = claims.get("roles");
        return value instanceof List<?> list ? (List<String>) list : List.of();
    }

    private String create(AuthPrincipal principal, String type, Duration ttl,
                          Boolean rememberMe, String sessionId) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .issuer(properties.issuer())
                .subject(String.valueOf(principal.userId()))
                .claim("username", principal.username())
                .claim("roles", principal.roles())
                .claim("tenantId", principal.tenantId())
                .claim("tenantCode", principal.tenantCode())
                .claim("isolationMode", principal.isolationMode())
                .claim("type", type)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)));
        if (rememberMe != null) {
            builder.claim("remember", rememberMe);
        }
        if (sessionId != null && !sessionId.isBlank()) {
            builder.claim("sid", sessionId);
        }
        return builder.signWith(key).compact();
    }
}
