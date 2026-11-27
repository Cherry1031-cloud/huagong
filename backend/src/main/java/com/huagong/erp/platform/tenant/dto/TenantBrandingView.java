package com.huagong.erp.platform.tenant.dto;

/**
 * Public tenant branding, safe to expose before login.
 */
public record TenantBrandingView(String code, String name, String logoUrl, String themeColor, String domain) {
}
