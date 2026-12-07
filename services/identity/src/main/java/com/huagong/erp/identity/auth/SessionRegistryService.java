package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Session registry used by online-user listing and kick-out. Redis is the
 * multi-replica source of truth; an in-memory map keeps single-instance/dev
 * runs (and tests with identity.redis-enabled=false) working.
 */
@Service
public class SessionRegistryService {

    private static final Logger log = LoggerFactory.getLogger(SessionRegistryService.class);
    private static final String SESSION_PREFIX = "huagong:session:";
    private static final String USER_PREFIX = "huagong:session:user:";
    private static final String TENANT_PREFIX = "huagong:session:tenant:";
    private static final String EXPIRY_KEY = "huagong:session:expiry";
    private static final String CLAIM_SCRIPT = """
            local due = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1],
                'LIMIT', 0, tonumber(ARGV[2]))
            if #due > 0 then
              redis.call('ZREM', KEYS[1], unpack(due))
            end
            return due
            """;

    private final IdentityProperties properties;
    private final StringRedisTemplate redis;
    private final Map<String, SessionRecord> fallback = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> fallbackIndex = new ConcurrentHashMap<>();

    public SessionRegistryService(IdentityProperties properties, StringRedisTemplate redis) {
        this.properties = properties;
        this.redis = redis;
    }

    public SessionRecord create(long tenantId, long userId, String username, String ip,
                                String userAgent, String refreshJti, Duration ttl) {
        return create(tenantId, userId, username, ip, userAgent, refreshJti, ttl,
                UUID.randomUUID().toString());
    }

    public SessionRecord create(long tenantId, long userId, String username, String ip,
                                String userAgent, String refreshJti, Duration ttl,
                                String sessionId) {
        Instant now = Instant.now();
        SessionRecord record = new SessionRecord(tenantId, sessionId, userId, username,
                truncate(ip, 64), truncate(userAgent, 500), now, now, refreshJti,
                now.plus(ttl));
        persist(record, ttl);
        return record;
    }

    public Optional<SessionRecord> find(long tenantId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        SessionRecord record = read(tenantId, sessionId);
        if (record == null) {
            return Optional.empty();
        }
        if (record.expiresAt().isBefore(Instant.now())) {
            delete(tenantId, sessionId);
            return Optional.empty();
        }
        return Optional.of(record);
    }

    public boolean updateRefresh(long tenantId, String sessionId, String refreshJti,
                                 Duration ttl) {
        Optional<SessionRecord> existing = find(tenantId, sessionId);
        if (existing.isEmpty()) {
            return false;
        }
        SessionRecord old = existing.get();
        Instant now = Instant.now();
        SessionRecord updated = new SessionRecord(old.tenantId(), old.sessionId(),
                old.userId(), old.username(), old.ip(), old.userAgent(), old.loginAt(),
                now, refreshJti, now.plus(ttl));
        persist(updated, ttl);
        return true;
    }

    public void delete(long tenantId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        SessionRecord record = read(tenantId, sessionId);
        if (properties.redisEnabled()) {
            try {
                redis.delete(sessionKey(tenantId, sessionId));
                if (record != null) {
                    redis.opsForSet().remove(userKey(tenantId, record.userId()), sessionId);
                }
                redis.opsForSet().remove(tenantKey(tenantId), sessionId);
                redis.opsForZSet().remove(EXPIRY_KEY,
                        tenantId + ":" + sessionId);
                fallback.remove(sessionKey(tenantId, sessionId));
                return;
            } catch (RuntimeException ex) {
                log.warn("redis unavailable, deleting session in memory only: {}",
                        ex.getMessage());
            }
        }
        SessionRecord removed = fallback.remove(sessionKey(tenantId, sessionId));
        if (removed != null) {
            Set<String> userIndex = fallbackIndex.get(userKey(tenantId, removed.userId()));
            if (userIndex != null) {
                userIndex.remove(sessionId);
            }
            Set<String> tenantIndex = fallbackIndex.get(tenantKey(tenantId));
            if (tenantIndex != null) {
                tenantIndex.remove(sessionId);
            }
        }
    }

    public void recordExpiry(SessionRecord record) {
        if (!properties.redisEnabled()) {
            return;
        }
        try {
            redis.opsForZSet().add(EXPIRY_KEY, member(record),
                    record.expiresAt().toEpochMilli());
        } catch (RuntimeException ex) {
            log.warn("redis unavailable, cannot record session expiry: {}", ex.getMessage());
        }
    }

    /**
     * Atomically removes and returns due expiry members. The Lua pop ensures
     * only one replica processes a given expired session.
     */
    public List<SessionRecord> claimExpired(Instant now, int limit) {
        List<SessionRecord> records = new ArrayList<>();
        if (properties.redisEnabled()) {
            try {
                DefaultRedisScript<List> script =
                        new DefaultRedisScript<>(CLAIM_SCRIPT, List.class);
                Object result = redis.execute(script, List.of(EXPIRY_KEY),
                        String.valueOf(now.toEpochMilli()), String.valueOf(limit));
                if (result instanceof List<?> members) {
                    for (Object member : members) {
                        String value = String.valueOf(member);
                        int split = value.indexOf(':');
                        if (split <= 0) {
                            continue;
                        }
                        long tenantId = Long.parseLong(value.substring(0, split));
                        String sessionId = value.substring(split + 1);
                        SessionRecord record = read(tenantId, sessionId);
                        if (record != null) {
                            records.add(record);
                        }
                    }
                }
                return records;
            } catch (RuntimeException ex) {
                log.warn("redis unavailable, scanning sessions in memory: {}",
                        ex.getMessage());
            }
        }
        synchronized (fallback) {
            for (SessionRecord record : fallback.values()) {
                if (!record.expiresAt().isAfter(now)) {
                    records.add(record);
                }
            }
            for (SessionRecord record : records) {
                fallback.remove(sessionKey(record.tenantId(), record.sessionId()));
                Set<String> userIndex = fallbackIndex.get(
                        userKey(record.tenantId(), record.userId()));
                if (userIndex != null) {
                    userIndex.remove(record.sessionId());
                }
                Set<String> tenantIndex = fallbackIndex.get(tenantKey(record.tenantId()));
                if (tenantIndex != null) {
                    tenantIndex.remove(record.sessionId());
                }
            }
        }
        return records;
    }

    public List<SessionRecord> list(long tenantId) {
        List<SessionRecord> records = new ArrayList<>();
        if (properties.redisEnabled()) {
            try {
                Set<String> ids = redis.opsForSet().members(tenantKey(tenantId));
                if (ids != null) {
                    for (String id : ids) {
                        SessionRecord record = read(tenantId, id);
                        if (record != null) {
                            records.add(record);
                        }
                    }
                }
            } catch (RuntimeException ex) {
                log.warn("redis unavailable, listing sessions from memory: {}",
                        ex.getMessage());
                records.addAll(fallbackForTenant(tenantId));
            }
        } else {
            records.addAll(fallbackForTenant(tenantId));
        }
        Instant now = Instant.now();
        records.removeIf(record -> record.expiresAt().isBefore(now));
        records.sort(Comparator.comparing(SessionRecord::lastSeenAt).reversed());
        return records;
    }

    private List<SessionRecord> fallbackForTenant(long tenantId) {
        return fallback.values().stream()
                .filter(record -> record.tenantId() == tenantId)
                .toList();
    }

    private void persist(SessionRecord record, Duration ttl) {
        String key = sessionKey(record.tenantId(), record.sessionId());
        String userIndex = userKey(record.tenantId(), record.userId());
        String tenantIndex = tenantKey(record.tenantId());
        if (properties.redisEnabled()) {
            try {
                redis.opsForHash().putAll(key, toMap(record));
                redis.expire(key, ttl);
                redis.opsForSet().add(userIndex, record.sessionId());
                redis.expire(userIndex, ttl);
                redis.opsForSet().add(tenantIndex, record.sessionId());
                redis.expire(tenantIndex, ttl);
                redis.opsForZSet().add(EXPIRY_KEY, member(record),
                        record.expiresAt().toEpochMilli());
                fallback.put(key, record);
                fallbackIndex.computeIfAbsent(userIndex,
                        ignored -> ConcurrentHashMap.newKeySet()).add(record.sessionId());
                fallbackIndex.computeIfAbsent(tenantIndex,
                        ignored -> ConcurrentHashMap.newKeySet()).add(record.sessionId());
                return;
            } catch (RuntimeException ex) {
                log.warn("redis unavailable, storing session in memory only: {}",
                        ex.getMessage());
            }
        }
        fallback.put(key, record);
        fallbackIndex.computeIfAbsent(userIndex, ignored -> ConcurrentHashMap.newKeySet())
                .add(record.sessionId());
        fallbackIndex.computeIfAbsent(tenantIndex, ignored -> ConcurrentHashMap.newKeySet())
                .add(record.sessionId());
    }

    private SessionRecord read(long tenantId, String sessionId) {
        String key = sessionKey(tenantId, sessionId);
        if (properties.redisEnabled()) {
            try {
                Map<Object, Object> data = redis.opsForHash().entries(key);
                if (!data.isEmpty()) {
                    return fromMap(data);
                }
            } catch (RuntimeException ex) {
                log.warn("redis unavailable, reading session from memory: {}", ex.getMessage());
            }
        }
        return fallback.get(key);
    }

    private static Map<String, String> toMap(SessionRecord record) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("tenantId", String.valueOf(record.tenantId()));
        map.put("sessionId", record.sessionId());
        map.put("userId", String.valueOf(record.userId()));
        map.put("username", record.username());
        map.put("ip", record.ip() == null ? "" : record.ip());
        map.put("userAgent", record.userAgent() == null ? "" : record.userAgent());
        map.put("loginAt", String.valueOf(record.loginAt().toEpochMilli()));
        map.put("lastSeenAt", String.valueOf(record.lastSeenAt().toEpochMilli()));
        map.put("refreshJti", record.refreshJti());
        map.put("expiresAt", String.valueOf(record.expiresAt().toEpochMilli()));
        return map;
    }

    private static SessionRecord fromMap(Map<Object, Object> data) {
        return new SessionRecord(
                Long.parseLong(String.valueOf(data.get("tenantId"))),
                String.valueOf(data.get("sessionId")),
                Long.parseLong(String.valueOf(data.get("userId"))),
                String.valueOf(data.get("username")),
                String.valueOf(data.get("ip")),
                String.valueOf(data.get("userAgent")),
                Instant.ofEpochMilli(Long.parseLong(String.valueOf(data.get("loginAt")))),
                Instant.ofEpochMilli(Long.parseLong(String.valueOf(data.get("lastSeenAt")))),
                String.valueOf(data.get("refreshJti")),
                Instant.ofEpochMilli(Long.parseLong(String.valueOf(data.get("expiresAt")))));
    }

    private static String sessionKey(long tenantId, String sessionId) {
        return SESSION_PREFIX + tenantId + ":" + sessionId;
    }

    private static String userKey(long tenantId, long userId) {
        return USER_PREFIX + tenantId + ":" + userId;
    }

    private static String tenantKey(long tenantId) {
        return TENANT_PREFIX + tenantId;
    }

    private static String member(SessionRecord record) {
        return record.tenantId() + ":" + record.sessionId();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    public record SessionRecord(
            long tenantId, String sessionId, long userId, String username,
            String ip, String userAgent, Instant loginAt, Instant lastSeenAt,
            String refreshJti, Instant expiresAt
    ) {
    }
}
