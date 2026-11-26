package com.huagong.erp.platform.auth.security;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IP-based failed-login rate limit. Protects against password spraying across
 * many usernames; per-user lockout is handled by LoginAttemptService.
 */
@Service
@RequiredArgsConstructor
public class LoginRateLimitService {

    private static final String PREFIX = "huagong:auth:ipfail:";

    @Value("${app.security.ip-failure-limit:30}")
    private int limit;

    @Value("${app.security.ip-failure-window-seconds:60}")
    private long windowSeconds;

    private final StringRedisTemplate redis;
    private final Map<String, Window> fallback = new ConcurrentHashMap<>();

    public void assertAllowed(String ip) {
        String key = key(ip);
        long count;
        try {
            String value = redis.opsForValue().get(key);
            count = value == null ? 0 : Long.parseLong(value);
        } catch (RuntimeException e) {
            Window window = fallback.get(key);
            count = window == null ? 0 : window.count();
        }
        if (count >= limit) {
            throw new BizException(ErrorCode.CONFLICT, "登录尝试过于频繁，请稍后再试");
        }
    }

    public void recordFailure(String ip) {
        String key = key(ip);
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, Duration.ofSeconds(windowSeconds));
            }
        } catch (RuntimeException e) {
            long minute = minute();
            fallback.compute(key, (k, current) -> {
                if (current == null || current.minute() != minute) {
                    return new Window(minute, 1);
                }
                return new Window(minute, current.count() + 1);
            });
            fallback.entrySet().removeIf(entry -> entry.getValue().minute() < minute - 1);
        }
    }

    private String key(String ip) {
        return PREFIX + (ip == null ? "unknown" : ip) + ":" + minute();
    }

    private long minute() {
        return System.currentTimeMillis() / 60_000;
    }

    private record Window(long minute, long count) {
    }
}
