package com.huagong.erp.platform.company;

/**
 * Currently selected company for the request, from the X-Company-Id header.
 * Null means "all companies" (platform views).
 */
public final class CompanyContext {

    private static final ThreadLocal<Long> HOLDER = new ThreadLocal<>();

    private CompanyContext() {
    }

    public static Long get() {
        return HOLDER.get();
    }

    public static void set(Long companyId) {
        HOLDER.set(companyId);
    }

    public static void clear() {
        HOLDER.remove();
    }
}
