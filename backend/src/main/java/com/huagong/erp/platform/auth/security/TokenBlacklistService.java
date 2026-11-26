package com.huagong.erp.platform.auth.security;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Redis-backed token blacklist with in-memory fallback when Redis is unavailable.
 */
@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private static final String PREFIX = "huagong:auth:blacklist:";

    private final StringRedisTemplate redis;
    private final Map<String, Instant> fallback = new ConcurrentHashMap<>();

    public void blacklist(String jti, Date expiration) {
        if (jti == null || expiration == null) {
            return;
        }
        long millis = expiration.getTime() - System.currentTimeMillis();
        if (millis <= 0) {
            return;
        }
        try {
            redis.opsForValue().set(PREFIX + jti, "1", Duration.ofMillis(millis));
        } catch (RuntimeException e) {
            fallback.put(jti, expiration.toInstant());
        }
    }

    public boolean isBlacklisted(String jti) {
        if (jti == null) {
            return false;
        }
        cleanup();
        if (fallback.containsKey(jti)) {
            return true;
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(PREFIX + jti));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void cleanup() {
        Instant now = Instant.now();
        fallback.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }
}
