package com.huagong.erp.platform.openapi.security;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public record ApiKeyPrincipal(String accessKey, Long tenantId, Set<String> scopes) {

    public static ApiKeyPrincipal of(String accessKey, Long tenantId, String scopes) {
        Set<String> values = scopes == null ? Set.of()
                : Arrays.stream(scopes.split(",")).map(String::trim)
                        .filter(item -> !item.isEmpty()).collect(Collectors.toSet());
        return new ApiKeyPrincipal(accessKey, tenantId, values);
    }

    public boolean hasScope(String scope) {
        return scopes.contains(scope);
    }
}
