package com.huagong.erp.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(
        String upstream,
        String jwtSecret,
        Map<String, String> routes,
        AuthNative authNative,
        Map<String, ServiceSwitch> services
) {
    public GatewayProperties {
        routes = routes == null ? Map.of() : Map.copyOf(routes);
        authNative = authNative == null ? new AuthNative(false, null) : authNative;
        services = services == null ? Map.of() : Map.copyOf(services);
    }

    /**
     * Feature switch for serving /api/v1/auth from identity-service. Off by
     * default; the monolith keeps handling login until ops enables it.
     */
    public record AuthNative(boolean enabled, String uri) {
    }

    /**
     * Per-service cutover switch. Keys are service names (crm, sales, ...);
     * the router owns the path-prefix mapping.
     */
    public record ServiceSwitch(boolean enabled, String uri) {
    }
}
