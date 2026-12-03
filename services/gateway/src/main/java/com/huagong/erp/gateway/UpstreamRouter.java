package com.huagong.erp.gateway;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.Map;

/**
 * Chooses the upstream for a request: the auth-native switch first, then the
 * longest matching configured prefix, then the default monolith upstream.
 */
@Component
public class UpstreamRouter {

    private static final String AUTH_PREFIX = "/api/v1/auth";

    private final GatewayProperties properties;

    public UpstreamRouter(GatewayProperties properties) {
        this.properties = properties;
    }

    public String resolve(String path) {
        GatewayProperties.AuthNative authNative = properties.authNative();
        if (authNative.enabled() && isAuthPath(path)
                && authNative.uri() != null && !authNative.uri().isBlank()) {
            return authNative.uri();
        }
        return properties.routes().entrySet().stream()
                .filter(entry -> path.startsWith(entry.getKey()))
                .filter(entry -> entry.getValue() != null && !entry.getValue().isBlank())
                .max(Comparator.comparingInt(entry -> entry.getKey().length()))
                .map(Map.Entry::getValue)
                .orElse(properties.upstream());
    }

    static boolean isAuthPath(String path) {
        return path.equals(AUTH_PREFIX) || path.startsWith(AUTH_PREFIX + "/");
    }
}
