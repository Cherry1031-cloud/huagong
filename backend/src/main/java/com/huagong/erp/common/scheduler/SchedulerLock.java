package com.huagong.erp.common.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Redis-based mutex for scheduled jobs. Multi-instance deployments use it so
 * only one node runs a given job per window. If Redis is unavailable the job is
 * skipped rather than risking duplicate side effects.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchedulerLock {

    private static final RedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    public <T> Optional<T> tryRun(String key, Duration ttl, Supplier<T> task) {
        String token = UUID.randomUUID().toString();
        Boolean acquired;
        try {
            acquired = redisTemplate.opsForValue().setIfAbsent(key, token, ttl);
        } catch (Exception ex) {
            log.warn("scheduler lock unavailable: key={}, error={}", key, ex.getMessage());
            return Optional.empty();
        }
        if (!Boolean.TRUE.equals(acquired)) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(task.get());
        } finally {
            release(key, token);
        }
    }

    private void release(String key, String token) {
        try {
            redisTemplate.execute(RELEASE_SCRIPT, List.of(key), token);
        } catch (Exception ex) {
            log.warn("failed to release scheduler lock: key={}, error={}", key, ex.getMessage());
        }
    }
}
