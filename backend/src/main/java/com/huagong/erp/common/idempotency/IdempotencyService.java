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
 * Keys distinguish PROCESSING ("1", in flight) from DONE ("2", committed with
 * code=0000): a retry after a lost response must return success idempotently for
 * DONE keys instead of an in-flight conflict so offline queues can dequeue items
 * that actually succeeded on the server.
 */
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private static final String PREFIX = "huagong:idem:";
    private static final String STATE_PROCESSING = "1";
    private static final String STATE_DONE = "2";

    private record LocalEntry(Instant expiresAt, boolean done) {
    }

    @Value("${app.security.idempotency-ttl-seconds:86400}")
    private long ttlSeconds;

    private final StringRedisTemplate redis;
    private final Map<String, LocalEntry> fallback = new ConcurrentHashMap<>();

    public boolean acquire(String key) {
        Duration ttl = Duration.ofSeconds(ttlSeconds);
        try {
            Boolean created = redis.opsForValue().setIfAbsent(PREFIX + key, STATE_PROCESSING, ttl);
            return Boolean.TRUE.equals(created);
        } catch (RuntimeException e) {
            cleanup();
            Instant now = Instant.now();
            LocalEntry fresh = new LocalEntry(now.plusSeconds(ttlSeconds), false);
            boolean[] acquired = {false};
            fallback.compute(key, (k, prev) -> {
                if (prev == null || prev.expiresAt().isBefore(now)) {
                    acquired[0] = true;
                    return fresh;
                }
                return prev;
            });
            return acquired[0];
        }
    }

    /** Marks a key as successfully completed so later replays return success without re-executing. */
    public void complete(String key) {
        Instant expiresAt = Instant.now().plusSeconds(ttlSeconds);
        try {
            redis.opsForValue().set(PREFIX + key, STATE_DONE, Duration.ofSeconds(ttlSeconds));
            fallback.remove(key);
        } catch (RuntimeException e) {
            fallback.put(key, new LocalEntry(expiresAt, true));
        }
    }

    public boolean isCompleted(String key) {
        LocalEntry local = fallback.get(key);
        if (local != null) {
            if (local.expiresAt().isBefore(Instant.now())) {
                fallback.remove(key, local);
            } else if (local.done()) {
                return true;
            }
        }
        try {
            return STATE_DONE.equals(redis.opsForValue().get(PREFIX + key));
        } catch (RuntimeException e) {
            return false;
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
        fallback.entrySet().removeIf(entry -> entry.getValue().expiresAt().isBefore(now));
    }
}
