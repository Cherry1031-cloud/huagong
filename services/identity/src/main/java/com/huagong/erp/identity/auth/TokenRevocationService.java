package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Revokes refresh/access tokens by JTI. Uses the same Redis key as the
 * monolith so a logout in either service is honoured by both. An in-memory
 * map keeps revocation working when Redis is disabled or unavailable (single
 * instance only).
 */
@Service
public class TokenRevocationService {

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);
    private static final String PREFIX = "huagong:auth:blacklist:";

    private final IdentityProperties properties;
    private final StringRedisTemplate redis;
    private final Map<String, Instant> fallback = new ConcurrentHashMap<>();

    public TokenRevocationService(IdentityProperties properties, StringRedisTemplate redis) {
        this.properties = properties;
        this.redis = redis;
    }

    public void revoke(String jti, Date expiration) {
        if (jti == null || expiration == null) {
            return;
        }
        long millis = expiration.getTime() - System.currentTimeMillis();
        if (millis <= 0) {
            return;
        }
        if (!properties.redisEnabled()) {
            fallback.put(jti, expiration.toInstant());
            return;
        }
        try {
            redis.opsForValue().set(PREFIX + jti, "1", Duration.ofMillis(millis));
        } catch (RuntimeException ex) {
            log.warn("redis unavailable, revoking token in memory only: {}", ex.getMessage());
            fallback.put(jti, expiration.toInstant());
        }
    }

    public boolean isRevoked(String jti) {
        if (jti == null) {
            return false;
        }
        cleanup();
        if (fallback.containsKey(jti)) {
            return true;
        }
        if (!properties.redisEnabled()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(PREFIX + jti));
        } catch (RuntimeException ex) {
            log.warn("redis unavailable, checking revocation in memory only: {}", ex.getMessage());
            return false;
        }
    }

    private void cleanup() {
        Instant now = Instant.now();
        fallback.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }
}
