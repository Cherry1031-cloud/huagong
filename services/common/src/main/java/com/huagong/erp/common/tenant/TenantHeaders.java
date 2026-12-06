package com.huagong.erp.common.tenant;

public final class TenantHeaders {

    public static final String TENANT_ID = "X-Tenant-Id";
    public static final String TENANT_CODE = "X-Tenant-Code";
    public static final String ISOLATION = "X-Tenant-Isolation";
    public static final String USER_ID = "X-User-Id";
    public static final String ROLES = "X-User-Roles";

    private TenantHeaders() {
    }
}
