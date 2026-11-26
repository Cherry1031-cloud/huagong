package com.huagong.erp.platform.auth.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Login failure counter. Uses Redis so multiple instances share lock state,
 * with an in-memory fallback when Redis is unavailable.
 */
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    private static final String FAIL_PREFIX = "huagong:auth:fail:";
    private static final String LOCK_PREFIX = "huagong:auth:lock:";

    @Value("${app.security.max-login-failures:5}")
    private int maxFailures;

    @Value("${app.security.lock-minutes:15}")
    private long lockMinutes;

    private final StringRedisTemplate redis;
    private final Map<String, Attempt> fallback = new ConcurrentHashMap<>();

    public boolean isLocked(String username) {
        Attempt attempt = fallback.get(username);
        if (attempt != null && attempt.lockedUntil() != null && attempt.lockedUntil().isAfter(Instant.now())) {
            return true;
        }
        if (attempt != null && attempt.lockedUntil() != null) {
            fallback.remove(username);
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(LOCK_PREFIX + username));
        } catch (RuntimeException e) {
            return false;
        }
    }

    public void onFailure(String username) {
        fallback.compute(username, (key, current) -> {
            int count = (current == null ? 0 : current.count()) + 1;
            if (count >= maxFailures) {
                return new Attempt(count, Instant.now().plus(lockMinutes, ChronoUnit.MINUTES));
            }
            return new Attempt(count, null);
        });
        try {
            String failKey = FAIL_PREFIX + username;
            Long count = redis.opsForValue().increment(failKey);
            if (count != null && count == 1) {
                redis.expire(failKey, Duration.ofMinutes(lockMinutes));
            }
            if (count != null && count >= maxFailures) {
                redis.opsForValue().set(LOCK_PREFIX + username, "1", Duration.ofMinutes(lockMinutes));
            }
        } catch (RuntimeException ignored) {
            // Redis unavailable: in-memory fallback above still enforces the lock.
        }
    }

    public void onSuccess(String username) {
        fallback.remove(username);
        try {
            redis.delete(List.of(FAIL_PREFIX + username, LOCK_PREFIX + username));
        } catch (RuntimeException ignored) {
            // ignore
        }
    }

    private record Attempt(int count, Instant lockedUntil) {
    }
}
