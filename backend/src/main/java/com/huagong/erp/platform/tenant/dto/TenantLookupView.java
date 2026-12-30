package com.huagong.erp.platform.tenant.dto;

/**
 * Public lightweight enterprise option for login: reveals only tenant code and display name
 * for active tenants that contain an active account with the given username.
 */
public record TenantLookupView(String code, String name) {
}
