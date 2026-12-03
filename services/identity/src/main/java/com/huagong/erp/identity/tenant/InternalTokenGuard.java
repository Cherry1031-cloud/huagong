package com.huagong.erp.identity.tenant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Constant-time comparison for X-Internal-Token on tenant lifecycle
 * endpoints. These endpoints are never reachable through the public gateway
 * route set.
 */
@Component
public class InternalTokenGuard {

    private final byte[] expected;

    public InternalTokenGuard(@Value("${identity.internal-token}") String internalToken) {
        this.expected = internalToken.getBytes(StandardCharsets.UTF_8);
    }

    public boolean isValid(String provided) {
        if (provided == null) {
            return false;
        }
        return MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.UTF_8));
    }
}
