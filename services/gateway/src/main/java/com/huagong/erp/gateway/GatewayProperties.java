package com.huagong.erp.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(
        String upstream,
        String jwtSecret,
        Map<String, String> routes,
        AuthNative authNative
) {
    public GatewayProperties {
        routes = routes == null ? Map.of() : Map.copyOf(routes);
        authNative = authNative == null ? new AuthNative(false, null) : authNative;
    }

    /**
     * Feature switch for serving /api/v1/auth from identity-service. Off by
     * default; the monolith keeps handling login until ops enables it.
     */
    public record AuthNative(boolean enabled, String uri) {
    }
}
