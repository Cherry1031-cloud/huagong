package com.huagong.erp.identity;

import java.time.LocalDate;

/**
 * Control-plane tenant row needed to route a login request.
 */
public record TenantDescriptor(
        long id,
        String code,
        String name,
        int status,
        String isolationMode,
        String dbName,
        Integer requireMfa,
        LocalDate expireAt
) {

    public boolean active() {
        return status == 1 && (expireAt == null || !expireAt.isBefore(LocalDate.now()));
    }

    public boolean mfaRequired() {
        return requireMfa != null && requireMfa == 1;
    }
}
