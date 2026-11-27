package com.huagong.erp.platform.auth.security;

import com.huagong.erp.platform.auth.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";
    public static final String TYPE_MFA = "mfa";

    private final JwtProperties properties;
    private final SecretKey key;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        byte[] secret = properties.getSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret);
    }

    public String createAccessToken(LoginUser user) {
        return createToken(user, TYPE_ACCESS, properties.getAccessTtl());
    }

    public String createRefreshToken(LoginUser user) {
        return createRefreshToken(user, false);
    }

    public String createRefreshToken(LoginUser user, boolean rememberMe) {
        return createToken(user, TYPE_REFRESH,
                rememberMe ? properties.getRememberTtl() : properties.getRefreshTtl(),
                rememberMe);
    }

    /**
     * Short-lived token issued after a correct password, before the second
     * factor is verified. It is not accepted as an access token.
     */
    public String createMfaToken(LoginUser user) {
        return createMfaToken(user, false);
    }

    public String createMfaToken(LoginUser user, boolean rememberMe) {
        return createToken(user, TYPE_MFA, properties.getMfaTtl(), rememberMe);
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.getIssuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private String createToken(LoginUser user, String type, java.time.Duration ttl) {
        return createToken(user, type, ttl, null);
    }

    private String createToken(LoginUser user, String type, java.time.Duration ttl, Boolean rememberMe) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .issuer(properties.getIssuer())
                .subject(String.valueOf(user.id()))
                .claim("username", user.username())
                .claim("roles", user.roles())
                .claim("tenantId", user.tenantId())
                .claim("type", type)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl.toMillis(), ChronoUnit.MILLIS)));
        if (rememberMe != null) {
            builder.claim("remember", rememberMe);
        }
        return builder.signWith(key).compact();
    }
}
