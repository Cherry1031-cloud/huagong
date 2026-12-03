package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IP-based failed-login rate limit. Protects against password spraying across
 * many usernames; per-account lockout lives in {@link LoginAttemptService}.
 */
@Service
public class LoginRateLimitService {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimitService.class);
    private static final String PREFIX = "huagong:auth:ipfail:";

    private final IdentityProperties properties;
    private final StringRedisTemplate redis;
    private final Map<String, Window> fallback = new ConcurrentHashMap<>();

    public LoginRateLimitService(IdentityProperties properties, StringRedisTemplate redis) {
        this.properties = properties;
        this.redis = redis;
    }

    public void assertAllowed(String ip) {
        int limit = properties.security().ipFailureLimit();
        String key = key(ip);
        long count;
        if (properties.redisEnabled()) {
            try {
                String value = redis.opsForValue().get(key);
                count = value == null ? 0 : Long.parseLong(value);
            } catch (RuntimeException ex) {
                log.warn("redis unavailable, rate limit uses memory only: {}", ex.getMessage());
                Window window = fallback.get(key);
                count = window == null ? 0 : window.count();
            }
        } else {
            Window window = fallback.get(key);
            count = window == null ? 0 : window.count();
        }
        if (count >= limit) {
            throw AuthException.conflict("登录尝试过于频繁，请稍后再试");
        }
    }

    public void recordFailure(String ip) {
        String key = key(ip);
        long windowSeconds = properties.security().ipFailureWindowSeconds();
        if (properties.redisEnabled()) {
            try {
                Long count = redis.opsForValue().increment(key);
                if (count != null && count == 1) {
                    redis.expire(key, Duration.ofSeconds(windowSeconds));
                }
            } catch (RuntimeException ex) {
                log.warn("redis unavailable, failure recorded in memory only: {}", ex.getMessage());
            }
        }
        long minute = minute();
        fallback.compute(key, (ignored, current) -> {
            if (current == null || current.minute() != minute) {
                return new Window(minute, 1);
            }
            return new Window(minute, current.count() + 1);
        });
        fallback.entrySet().removeIf(entry -> entry.getValue().minute() < minute - 1);
    }

    private String key(String ip) {
        return PREFIX + (ip == null || ip.isBlank() ? "unknown" : ip) + ":" + minute();
    }

    private long minute() {
        return System.currentTimeMillis() / 60_000;
    }

    private record Window(long minute, long count) {
    }
}
