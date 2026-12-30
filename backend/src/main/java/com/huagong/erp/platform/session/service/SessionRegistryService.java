package com.huagong.erp.platform.session.service;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.JwtService;
import com.huagong.erp.platform.auth.security.TokenBlacklistService;
import com.huagong.erp.platform.session.dto.SessionView;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active login sessions in Redis so online sessions can be listed and kicked.
 * Both access jti and refresh jti are blacklisted on kick (refresh already checks blacklist).
 */
@Service
@RequiredArgsConstructor
public class SessionRegistryService {

    private static final String KEY_PREFIX = "huagong:auth:session:";
    private static final String INDEX_PREFIX = "huagong:auth:session-index:";
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final StringRedisTemplate redis;
    private final TokenBlacklistService blacklistService;
    private final JwtService jwtService;

    /** Fallback mirror for resilience and immediate consistency after write. */
    private final Map<String, Map<String, String>> mirror = new ConcurrentHashMap<>();

    public void record(String accessToken, String refreshToken, String ip, String ua) {
        if (accessToken == null || accessToken.isBlank()) {
            return;
        }
        try {
            Claims claims = jwtService.parse(accessToken);
            String jti = claims.getId();
            long tenantId = tenantOf(claims);
            long now = System.currentTimeMillis();
            Map<String, String> fields = new HashMap<>();
            fields.put("sessionId", jti);
            fields.put("tenantId", String.valueOf(tenantId));
            fields.put("userId", claims.getSubject());
            fields.put("username", claims.get("username", String.class) == null
                    ? "" : claims.get("username", String.class));
            String[] client = clientInfo(ip, ua);
            fields.put("ip", client[0]);
            fields.put("userAgent", client[1]);
            fields.put("loginAt", iso(now));
            fields.put("lastSeenAt", iso(now));
            long expMillis = claims.getExpiration().getTime();
            fields.put("expiresAt", iso(expMillis));
            fields.put("accessJti", jti);
            fields.put("accessExp", String.valueOf(expMillis));

            long maxExp = expMillis;
            if (refreshToken != null && !refreshToken.isBlank()) {
                try {
                    Claims refreshClaims = jwtService.parse(refreshToken);
                    fields.put("refreshJti", refreshClaims.getId());
                    long refreshExp = refreshClaims.getExpiration().getTime();
                    fields.put("refreshExp", String.valueOf(refreshExp));
                    maxExp = Math.max(maxExp, refreshExp);
                } catch (JwtException | IllegalArgumentException ignored) {
                    // refresh token already expired; still record access session
                }
            }
            long ttlSeconds = Math.max(60, (maxExp - now) / 1000);
            String hashKey = key(tenantId, jti);
            mirror.put(hashKey, new HashMap<>(fields));
            try {
                redis.opsForHash().putAll(hashKey, fields);
                redis.expire(hashKey, Duration.ofSeconds(ttlSeconds));
                redis.opsForSet().add(indexKey(tenantId), jti);
                redis.expire(indexKey(tenantId), Duration.ofSeconds(ttlSeconds + 3600));
            } catch (RuntimeException ignored) {
                // Redis temporarily unavailable: mirror fallback still serves listing.
            }
        } catch (JwtException | IllegalArgumentException ignored) {
            // ignore malformed tokens
        }
    }

    public com.huagong.erp.common.api.PageResult<SessionView> page(Long requestedTenantId,
                                                                    long current, long size, boolean superUser) {
        long tenantId = resolveTenant(requestedTenantId, superUser);
        Map<String, Map<String, String>> found = new HashMap<>();
        try {
            Set<String> members = redis.opsForSet().members(indexKey(tenantId));
            if (members != null) {
                for (String jti : members) {
                    Map<Object, Object> raw = redis.opsForHash().entries(key(tenantId, jti));
                    if (raw.isEmpty()) {
                        redis.opsForSet().remove(indexKey(tenantId), jti);
                        mirror.remove(key(tenantId, jti));
                        continue;
                    }
                    Map<String, String> fields = new HashMap<>();
                    raw.forEach((k, v) -> fields.put(String.valueOf(k), String.valueOf(v)));
                    found.put(jti, fields);
                }
            }
        } catch (RuntimeException ignored) {
            // fall back to mirror below
        }
        mirror.forEach((k, v) -> {
            if (String.valueOf(tenantId).equals(v.get("tenantId"))) {
                found.putIfAbsent(v.get("sessionId"), v);
            }
        });

        List<SessionView> all = new ArrayList<>();
        for (Map<String, String> m : found.values()) {
            all.add(new SessionView(m.get("sessionId"), m.get("userId"), m.get("username"),
                    m.get("ip"), m.get("userAgent"), m.get("loginAt"), m.get("lastSeenAt"), m.get("expiresAt")));
        }
        all.sort(Comparator.comparing(SessionView::loginAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        long safeCurrent = Math.max(1, current);
        long safeSize = size <= 0 ? 20 : Math.min(size, 500);
        long fromLong = (safeCurrent - 1) * safeSize;
        int from = (int) Math.min(fromLong, all.size());
        int to = (int) Math.min(fromLong + safeSize, all.size());
        return new com.huagong.erp.common.api.PageResult<>(all.subList(from, to), all.size(), safeCurrent, safeSize);
    }

    public boolean kick(String sessionId, Long requestedTenantId, boolean superUser) {
        long tenantId = resolveTenant(requestedTenantId, superUser);
        String hashKey = key(tenantId, sessionId);
        Map<String, String> fields = loadFields(hashKey, tenantId, sessionId);
        if (fields.isEmpty()) {
            return false;
        }
        blacklistField(fields, "accessJti", "accessExp");
        blacklistField(fields, "refreshJti", "refreshExp");
        removeKeys(hashKey, tenantId, sessionId);
        return true;
    }

    public int kickUser(Long userId, Long requestedTenantId, boolean superUser) {
        long tenantId = resolveTenant(requestedTenantId, superUser);
        List<String> toKick = new ArrayList<>();
        mirror.forEach((k, v) -> {
            if (String.valueOf(tenantId).equals(v.get("tenantId"))
                    && String.valueOf(userId).equals(v.get("userId"))) {
                toKick.add(v.get("sessionId"));
            }
        });
        try {
            Set<String> members = redis.opsForSet().members(indexKey(tenantId));
            if (members != null) {
                for (String jti : members) {
                    Object uid = redis.opsForHash().get(key(tenantId, jti), "userId");
                    if (uid != null && String.valueOf(userId).equals(String.valueOf(uid))) {
                        toKick.add(jti);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // mirror already collected
        }
        Set<String> unique = Set.copyOf(toKick);
        for (String sessionId : unique) {
            kick(sessionId, tenantId, superUser);
        }
        return unique.size();
    }

    /** Called before issuing rotated tokens so a refreshed device replaces its previous online entry. */
    public void removeSessionByRefreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try {
            Claims claims = jwtService.parse(refreshToken);
            String refreshJti = claims.getId();
            long tenantId = tenantOf(claims);
            List<String> toRemove = new ArrayList<>();
            mirror.forEach((k, v) -> {
                if (String.valueOf(tenantId).equals(v.get("tenantId"))
                        && refreshJti.equals(v.get("refreshJti"))) {
                    toRemove.add(v.get("sessionId"));
                }
            });
            try {
                Set<String> members = redis.opsForSet().members(indexKey(tenantId));
                if (members != null) {
                    for (String jti : members) {
                        Object rj = redis.opsForHash().get(key(tenantId, jti), "refreshJti");
                        if (rj != null && refreshJti.equals(String.valueOf(rj))) {
                            toRemove.add(jti);
                        }
                    }
                }
            } catch (RuntimeException ignored) {
                // mirror handled above
            }
            for (String sessionId : Set.copyOf(toRemove)) {
                removeKeys(key(tenantId, sessionId), tenantId, sessionId);
            }
        } catch (JwtException | IllegalArgumentException ignored) {
            // ignore malformed refresh token
        }
    }

    public void removeByTokens(String accessToken, String refreshToken) {
        removeSingleToken(accessToken);
        removeSingleToken(refreshToken);
    }

    private void removeSingleToken(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        try {
            Claims claims = jwtService.parse(token);
            long tenantId = tenantOf(claims);
            String jti = claims.getId();
            String hashKey = key(tenantId, jti);
            // Only remove session record when this token is the session's active access token;
            // for rotated refresh tokens keep the session alive.
            Map<String, String> fields = loadFields(hashKey, tenantId, jti);
            if (jti.equals(fields.get("accessJti"))) {
                removeKeys(hashKey, tenantId, jti);
            }
        } catch (JwtException | IllegalArgumentException ignored) {
            // ignore
        }
    }

    private Map<String, String> loadFields(String hashKey, long tenantId, String jti) {
        try {
            Map<Object, Object> raw = redis.opsForHash().entries(hashKey);
            if (!raw.isEmpty()) {
                Map<String, String> fields = new HashMap<>();
                raw.forEach((k, v) -> fields.put(String.valueOf(k), String.valueOf(v)));
                return fields;
            }
        } catch (RuntimeException ignored) {
            // use mirror
        }
        return mirror.getOrDefault(hashKey, Map.of());
    }

    private void removeKeys(String hashKey, long tenantId, String jti) {
        mirror.remove(hashKey);
        try {
            redis.delete(hashKey);
            redis.opsForSet().remove(indexKey(tenantId), jti);
        } catch (RuntimeException ignored) {
            // already removed from mirror
        }
    }

    private void blacklistField(Map<String, String> fields, String jtiField, String expField) {
        String jti = fields.get(jtiField);
        String exp = fields.get(expField);
        if (jti != null && exp != null) {
            try {
                blacklistService.blacklist(jti, new Date(Long.parseLong(exp)));
            } catch (NumberFormatException ignored) {
                // skip malformed expiry
            }
        }
    }

    private long resolveTenant(Long requestedTenantId, boolean superUser) {
        if (superUser && requestedTenantId != null) {
            return requestedTenantId;
        }
        return TenantContext.getOrDefault();
    }

    private long tenantOf(Claims claims) {
        Object raw = claims.get("tenantId");
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw != null) {
            try {
                return Long.parseLong(String.valueOf(raw));
            } catch (NumberFormatException ignored) {
                // fallback below
            }
        }
        return TenantContext.getOrDefault();
    }

    private static String[] clientInfo(String ip, String ua) {
        HttpServletRequest req = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            req = attrs.getRequest();
        }
        String realIp = ip;
        if ((realIp == null || realIp.isBlank()) && req != null) {
            String xff = req.getHeader("X-Forwarded-For");
            realIp = xff != null && !xff.isBlank() ? xff.split(",")[0].trim() : req.getRemoteAddr();
        }
        String agent = ua;
        if ((agent == null || agent.isBlank()) && req != null) {
            agent = req.getHeader("User-Agent");
        }
        if (agent != null && agent.length() > 300) {
            agent = agent.substring(0, 300);
        }
        return new String[]{realIp == null ? "" : realIp, agent == null ? "" : agent};
    }

    private static String key(long tenantId, String jti) {
        return KEY_PREFIX + tenantId + ":" + jti;
    }

    private static String indexKey(long tenantId) {
        return INDEX_PREFIX + tenantId;
    }

    private static String iso(long epochMs) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault()).format(FMT);
    }
}
