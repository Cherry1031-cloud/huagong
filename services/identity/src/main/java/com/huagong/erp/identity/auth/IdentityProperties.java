package com.huagong.erp.identity.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Authentication settings for native login. Values are optional in the
 * configuration; defaults here keep the service startable with only the
 * existing tenant directory variables.
 */
@ConfigurationProperties(prefix = "identity")
public record IdentityProperties(
        boolean nativeAuthEnabled,
        boolean redisEnabled,
        Jwt jwt,
        Mfa mfa,
        Security security
) {

    public IdentityProperties {
        jwt = jwt == null ? new Jwt(null, null, null, null, null, null) : jwt;
        mfa = mfa == null ? new Mfa(null, null, null) : mfa;
        security = security == null ? new Security(0, 0, 0, 0) : security;
    }

    public record Jwt(
            String secret,
            String issuer,
            Duration accessTtl,
            Duration refreshTtl,
            Duration rememberTtl,
            Duration mfaTtl
    ) {
        public Jwt {
            secret = isBlank(secret) ? "change-me-at-least-32-bytes-long-for-gateway" : secret;
            issuer = isBlank(issuer) ? "huagong-erp" : issuer;
            accessTtl = accessTtl == null ? Duration.ofHours(2) : accessTtl;
            refreshTtl = refreshTtl == null ? Duration.ofDays(7) : refreshTtl;
            rememberTtl = rememberTtl == null ? Duration.ofDays(30) : rememberTtl;
            mfaTtl = mfaTtl == null ? Duration.ofMinutes(5) : mfaTtl;
        }
    }

    public record Mfa(String secretKeys, String secretKey, String issuer) {
        public Mfa {
            secretKeys = secretKeys == null ? "" : secretKeys;
            secretKey = isBlank(secretKey) ? "huagong-erp-dev-mfa-key-change-me" : secretKey;
            issuer = isBlank(issuer) ? "山东宇硕化工有限公司" : issuer;
        }
    }

    public record Security(
            int maxLoginFailures,
            long lockMinutes,
            int ipFailureLimit,
            long ipFailureWindowSeconds
    ) {
        public Security {
            maxLoginFailures = maxLoginFailures <= 0 ? 5 : maxLoginFailures;
            lockMinutes = lockMinutes <= 0 ? 15 : lockMinutes;
            ipFailureLimit = ipFailureLimit <= 0 ? 30 : ipFailureLimit;
            ipFailureWindowSeconds = ipFailureWindowSeconds <= 0 ? 60 : ipFailureWindowSeconds;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
