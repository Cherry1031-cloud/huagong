package com.huagong.erp.platform.auth.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory token blacklist for logout/refresh rotation. Replace with Redis
 * when the platform runs more than one instance.
 */
@Service
public class TokenBlacklistService {

    private final Map<String, Instant> entries = new ConcurrentHashMap<>();

    public void blacklist(String jti, Date expiration) {
        if (jti == null || expiration == null) {
            return;
        }
        entries.put(jti, expiration.toInstant());
    }

    public boolean isBlacklisted(String jti) {
        if (jti == null) {
            return false;
        }
        cleanup();
        return entries.containsKey(jti);
    }

    private void cleanup() {
        Instant now = Instant.now();
        entries.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }
}
