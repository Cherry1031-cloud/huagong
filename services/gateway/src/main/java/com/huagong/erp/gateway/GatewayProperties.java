package com.huagong.erp.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(
        String upstream,
        String jwtSecret,
        Map<String, String> routes
) {
    public GatewayProperties {
        routes = routes == null ? Map.of() : Map.copyOf(routes);
    }
}
