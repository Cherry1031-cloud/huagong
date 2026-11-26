package com.huagong.erp.common.tenant;

/**
 * Current tenant. The platform is single-tenant for now (id = 1); the column
 * and context are reserved for future multi-tenant support.
 */
public final class TenantContext {

    public static final long DEFAULT_TENANT_ID = 1L;

    private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static Long get() {
        return CURRENT.get();
    }

    public static long getOrDefault() {
        Long tenantId = CURRENT.get();
        return tenantId == null ? DEFAULT_TENANT_ID : tenantId;
    }

    public static void set(Long tenantId) {
        CURRENT.set(tenantId);
    }

    public static void clear() {
        CURRENT.remove();
    }
}
