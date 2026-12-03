package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-account failure counter with a temporary lock. Shares Redis keys with
 * the monolith ({@code huagong:auth:fail/lock:<tenant>:<user>}) so lock state
 * survives either service handling the next attempt. Falls back to memory
 * when Redis is disabled or unavailable.
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);
    private static final String FAIL_PREFIX = "huagong:auth:fail:";
    private static final String LOCK_PREFIX = "huagong:auth:lock:";

    private final IdentityProperties properties;
    private final StringRedisTemplate redis;
    private final Map<String, Attempt> fallback = new ConcurrentHashMap<>();

    public LoginAttemptService(IdentityProperties properties, StringRedisTemplate redis) {
        this.properties = properties;
        this.redis = redis;
    }

    public boolean isLocked(String key) {
        Attempt attempt = fallback.get(key);
        if (attempt != null) {
            if (attempt.lockedUntil() != null && attempt.lockedUntil().isAfter(Instant.now())) {
                return true;
            }
            if (attempt.lockedUntil() != null) {
                fallback.remove(key);
            }
        }
        if (!properties.redisEnabled()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(LOCK_PREFIX + key));
        } catch (RuntimeException ex) {
            log.warn("redis unavailable, checking lock in memory only: {}", ex.getMessage());
            return false;
        }
    }

    public void onFailure(String key) {
        int maxFailures = properties.security().maxLoginFailures();
        long lockMinutes = properties.security().lockMinutes();
        fallback.compute(key, (ignored, current) -> {
            int count = (current == null ? 0 : current.count()) + 1;
            if (count >= maxFailures) {
                return new Attempt(count, Instant.now().plus(lockMinutes, ChronoUnit.MINUTES));
            }
            return new Attempt(count, null);
        });
        if (!properties.redisEnabled()) {
            return;
        }
        try {
            String failKey = FAIL_PREFIX + key;
            Long count = redis.opsForValue().increment(failKey);
            if (count != null && count == 1) {
                redis.expire(failKey, Duration.ofMinutes(lockMinutes));
            }
            if (count != null && count >= maxFailures) {
                redis.opsForValue().set(LOCK_PREFIX + key, "1", Duration.ofMinutes(lockMinutes));
            }
        } catch (RuntimeException ex) {
            log.warn("redis unavailable, failure recorded in memory only: {}", ex.getMessage());
        }
    }

    public void onSuccess(String key) {
        fallback.remove(key);
        if (!properties.redisEnabled()) {
            return;
        }
        try {
            redis.delete(List.of(FAIL_PREFIX + key, LOCK_PREFIX + key));
        } catch (RuntimeException ex) {
            log.warn("redis unavailable, failed to clear attempt counter: {}", ex.getMessage());
        }
    }

    private record Attempt(int count, Instant lockedUntil) {
    }
}
