package com.huagong.erp.common.tenant;

import com.huagong.erp.common.api.BizException;

import java.util.List;

/**
 * Request-scoped tenant identity. Business services are servlet-based, so a
 * ThreadLocal is safe for the whole request (including JDBC calls).
 */
public final class TenantContext {

    public static final String SHARED = "SHARED";
    public static final String SCHEMA = "SCHEMA";
    public static final String DATABASE = "DATABASE";

    private static final ThreadLocal<TenantIdentity> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(TenantIdentity identity) {
        HOLDER.set(identity);
    }

    public static TenantIdentity get() {
        return HOLDER.get();
    }

    public static TenantIdentity require() {
        TenantIdentity identity = HOLDER.get();
        if (identity == null) {
            throw BizException.unauthorized("缺少租户上下文");
        }
        return identity;
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static long tenantId() {
        return require().tenantId();
    }

    public static long userId() {
        return require().userId();
    }

    public record TenantIdentity(
            long tenantId,
            String tenantCode,
            String isolationMode,
            long userId,
            List<String> roles
    ) {
        public TenantIdentity {
            roles = roles == null ? List.of() : List.copyOf(roles);
            isolationMode = isolationMode == null || isolationMode.isBlank()
                    ? SHARED : isolationMode.trim().toUpperCase();
        }

        public boolean isShared() {
            return SHARED.equals(isolationMode);
        }

        public boolean isSchema() {
            return SCHEMA.equals(isolationMode);
        }

        public boolean isDatabase() {
            return DATABASE.equals(isolationMode);
        }
    }
}
