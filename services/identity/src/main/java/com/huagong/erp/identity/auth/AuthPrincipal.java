package com.huagong.erp.identity.auth;

import java.util.List;

public record AuthPrincipal(
        long userId,
        String username,
        List<String> roles,
        long tenantId,
        String tenantCode,
        String isolationMode
) {
    public AuthPrincipal {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }
}
