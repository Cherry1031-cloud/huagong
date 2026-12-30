package com.huagong.erp.common.idempotency;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Idempotency key store. Redis is the primary store; an in-memory map keeps
 * duplicate protection working on a single instance when Redis is unavailable.
 */
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private static final String PREFIX = "huagong:idem:";

    @Value("${app.security.idempotency-ttl-seconds:86400}")
    private long ttlSeconds;

    private final StringRedisTemplate redis;
    private final Map<String, Instant> fallback = new ConcurrentHashMap<>();

    public boolean acquire(String key) {
        try {
            Boolean created = redis.opsForValue().setIfAbsent(PREFIX + key, "1", Duration.ofSeconds(ttlSeconds));
            return Boolean.TRUE.equals(created);
        } catch (RuntimeException e) {
            cleanup();
            return fallback.putIfAbsent(key, Instant.now().plusSeconds(ttlSeconds)) == null;
        }
    }

    public void release(String key) {
        try {
            redis.delete(PREFIX + key);
        } catch (RuntimeException ignored) {
            // fall through to local cleanup
        }
        fallback.remove(key);
    }

    private void cleanup() {
        Instant now = Instant.now();
        fallback.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }
}
