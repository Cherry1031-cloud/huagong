package com.huagong.erp.gateway;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Chooses the upstream for a request: auth-native first, then a service
 * cutover switch, then the longest matching configured prefix, then the
 * default monolith upstream. Every service switch is off by default.
 */
@Component
public class UpstreamRouter {

    private static final String AUTH_PREFIX = "/api/v1/auth";

    static final Map<String, List<String>> SERVICE_PREFIXES = Map.ofEntries(
            Map.entry("crm", List.of("/api/v1/crm/")),
            Map.entry("sales", List.of("/api/v1/sales/")),
            Map.entry("inventory", List.of("/api/v1/inventory/")),
            Map.entry("purchase", List.of("/api/v1/purchase/")),
            Map.entry("finance", List.of("/api/v1/finance/")),
            Map.entry("hr", List.of("/api/v1/hr/", "/api/v1/performance/")),
            Map.entry("approval", List.of("/api/v1/approval/", "/api/v1/approval-flows",
                    "/api/v1/approvals")),
            Map.entry("quality", List.of("/api/v1/quality/")),
            Map.entry("manufacturing", List.of("/api/v1/manufacturing/")),
            Map.entry("sessions", List.of("/api/v1/system/sessions")),
            Map.entry("permissions", List.of("/api/v1/system/permission-templates",
                    "/api/v1/system/permission-changes", "/api/v1/system/roles")));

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
        String serviceUpstream = resolveService(path);
        if (serviceUpstream != null) {
            return serviceUpstream;
        }
        return properties.routes().entrySet().stream()
                .filter(entry -> path.startsWith(entry.getKey()))
                .filter(entry -> entry.getValue() != null && !entry.getValue().isBlank())
                .max(Comparator.comparingInt(entry -> entry.getKey().length()))
                .map(Map.Entry::getValue)
                .orElse(properties.upstream());
    }

    private String resolveService(String path) {
        for (Map.Entry<String, GatewayProperties.ServiceSwitch> entry
                : properties.services().entrySet()) {
            GatewayProperties.ServiceSwitch service = entry.getValue();
            if (service == null || !service.enabled()
                    || service.uri() == null || service.uri().isBlank()) {
                continue;
            }
            List<String> prefixes = SERVICE_PREFIXES.get(entry.getKey());
            if (prefixes != null && prefixes.stream().anyMatch(path::startsWith)) {
                return service.uri();
            }
        }
        return null;
    }

    static boolean isAuthPath(String path) {
        return path.equals(AUTH_PREFIX) || path.startsWith(AUTH_PREFIX + "/");
    }
}
