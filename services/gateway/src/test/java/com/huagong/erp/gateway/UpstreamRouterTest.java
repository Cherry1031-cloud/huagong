package com.huagong.erp.gateway;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class UpstreamRouterTest {

    private static final String MONOLITH = "http://backend:8080";
    private static final String IDENTITY = "http://identity:8080";

    @Test
    void authStaysOnMonolithByDefault() {
        UpstreamRouter router = router(false, Map.of());

        assertThat(router.resolve("/api/v1/auth/login")).isEqualTo(MONOLITH);
        assertThat(router.resolve("/api/v1/auth/refreshToken")).isEqualTo(MONOLITH);
    }

    @Test
    void authMovesToIdentityWhenSwitchIsEnabled() {
        UpstreamRouter router = router(true, Map.of());

        assertThat(router.resolve("/api/v1/auth/login")).isEqualTo(IDENTITY);
        assertThat(router.resolve("/api/v1/auth/mfa/verify")).isEqualTo(IDENTITY);
        assertThat(router.resolve("/api/v1/auth")).isEqualTo(IDENTITY);
    }

    @Test
    void enabledSwitchDoesNotCaptureLookalikePaths() {
        UpstreamRouter router = router(true, Map.of());

        assertThat(router.resolve("/api/v1/authorization/list")).isEqualTo(MONOLITH);
        assertThat(router.resolve("/api/v1/crm/customer")).isEqualTo(MONOLITH);
    }

    @Test
    void longestPrefixRouteStillWinsOutsideAuth() {
        UpstreamRouter router = router(true, Map.of(
                "/api/v1/report/", "http://report:8080",
                "/api/", "http://legacy:8080"));

        assertThat(router.resolve("/api/v1/report/sales")).isEqualTo("http://report:8080");
        assertThat(router.resolve("/api/v1/crm/customer")).isEqualTo("http://legacy:8080");
    }

    private static UpstreamRouter router(boolean authNativeEnabled, Map<String, String> routes) {
        return new UpstreamRouter(new GatewayProperties(
                MONOLITH,
                "test-secret-at-least-32-bytes-long",
                routes,
                new GatewayProperties.AuthNative(authNativeEnabled, IDENTITY)));
    }
}
