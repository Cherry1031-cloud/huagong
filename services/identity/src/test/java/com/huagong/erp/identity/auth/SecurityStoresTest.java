package com.huagong.erp.identity.auth;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * In-memory (redis-disabled) behaviour of the token revocation and login
 * throttling stores.
 */
class SecurityStoresTest {

    private static final IdentityProperties MEMORY = new IdentityProperties(
            false, false, null, null, new IdentityProperties.Security(3, 15, 2, 60));

    @Test
    void revocationOnlyAppliesToUnexpiredTokens() {
        TokenRevocationService store = new TokenRevocationService(MEMORY, null);

        store.revoke("jti-live", new Date(System.currentTimeMillis() + 60_000));
        store.revoke("jti-expired", new Date(System.currentTimeMillis() - 60_000));

        assertThat(store.isRevoked("jti-live")).isTrue();
        assertThat(store.isRevoked("jti-expired")).isFalse();
        assertThat(store.isRevoked("jti-unknown")).isFalse();
        assertThat(store.isRevoked(null)).isFalse();
    }

    @Test
    void accountLocksAfterMaxFailuresAndClearsOnSuccess() {
        LoginAttemptService store = new LoginAttemptService(MEMORY, null);
        String key = "default:alice";

        store.onFailure(key);
        store.onFailure(key);
        assertThat(store.isLocked(key)).isFalse();

        store.onFailure(key);
        assertThat(store.isLocked(key)).isTrue();

        store.onSuccess(key);
        assertThat(store.isLocked(key)).isFalse();
    }

    @Test
    void ipLimitRejectsFurtherAttemptsInWindow() {
        LoginRateLimitService store = new LoginRateLimitService(MEMORY, null);
        String ip = "203.0.113.9";

        store.recordFailure(ip);
        store.recordFailure(ip);

        assertThatThrownBy(() -> store.assertAllowed(ip))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("过于频繁");
        assertThatCode(() -> store.assertAllowed("203.0.113.10"))
                .doesNotThrowAnyException();
    }

    @Test
    void propertiesFallBackToSafeDefaults() {
        IdentityProperties empty = new IdentityProperties(false, false, null, null, null);

        assertThat(empty.jwt().secret()).hasSizeGreaterThanOrEqualTo(32);
        assertThat(empty.jwt().accessTtl()).isEqualTo(Duration.ofHours(2));
        assertThat(empty.security().maxLoginFailures()).isEqualTo(5);
        assertThat(empty.security().lockMinutes()).isEqualTo(15);
    }
}
