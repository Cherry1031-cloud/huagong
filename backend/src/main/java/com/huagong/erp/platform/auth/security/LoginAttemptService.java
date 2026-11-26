package com.huagong.erp.platform.auth.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory login failure counter. Single-instance only; move to Redis later.
 */
@Service
public class LoginAttemptService {

    @Value("${app.security.max-login-failures:5}")
    private int maxFailures;

    @Value("${app.security.lock-minutes:15}")
    private long lockMinutes;

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    public boolean isLocked(String username) {
        Attempt attempt = attempts.get(username);
        if (attempt == null) {
            return false;
        }
        if (attempt.lockedUntil() != null && attempt.lockedUntil().isAfter(Instant.now())) {
            return true;
        }
        if (attempt.lockedUntil() != null) {
            attempts.remove(username);
        }
        return false;
    }

    public void onFailure(String username) {
        attempts.compute(username, (key, current) -> {
            int count = (current == null ? 0 : current.count()) + 1;
            if (count >= maxFailures) {
                return new Attempt(count, Instant.now().plus(lockMinutes, ChronoUnit.MINUTES));
            }
            return new Attempt(count, null);
        });
    }

    public void onSuccess(String username) {
        attempts.remove(username);
    }

    private record Attempt(int count, Instant lockedUntil) {
    }
}
