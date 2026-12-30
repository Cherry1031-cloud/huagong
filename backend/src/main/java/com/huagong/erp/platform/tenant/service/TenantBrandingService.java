package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.tenant.dto.TenantBrandingView;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class TenantBrandingService {

    private static final String DEFAULT_CODE = "default";

    private final SysTenantMapper tenantMapper;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    /**
     * Username -> candidate active tenants for passwordless-of-tenant-code login UX.
     * Never touches password hashes and never verifies passwords, so callers can only
     * learn tenant codes/names (already public via /public/tenant/branding?tenantCode=...).
     */
    public java.util.List<com.huagong.erp.platform.tenant.dto.TenantLookupView> lookupByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return java.util.List.of();
        }
        String uname = username.trim();
        if (uname.length() > 64) {
            return java.util.List.of();
        }
        return jdbc.query(
                """
                SELECT DISTINCT t.code, t.name
                  FROM sys_tenant t
                  JOIN sys_user u ON u.tenant_id = t.id
                 WHERE u.username = ? AND u.deleted_at IS NULL AND u.status = 1
                   AND t.deleted_at IS NULL AND t.status = 1
                   AND (t.expire_at IS NULL OR t.expire_at >= CURRENT_DATE)
                 ORDER BY CASE WHEN t.code = 'default' THEN 1 ELSE 0 END, t.code
                """,
                (rs, rowNum) -> new com.huagong.erp.platform.tenant.dto.TenantLookupView(
                        rs.getString(1), rs.getString(2)),
                uname);
    }

    /**
     * Resolve branding by explicit tenant code, then by request host, then fall
     * back to the platform tenant. Expired/disabled tenants are never exposed.
     */
    public TenantBrandingView resolve(String tenantCode, String forwardedHost, String host) {
        SysTenant tenant = null;
        if (StringUtils.hasText(tenantCode)) {
            tenant = tenantMapper.selectOne(Wrappers.<SysTenant>lambdaQuery()
                    .eq(SysTenant::getCode, tenantCode.trim().toLowerCase())
                    .last("limit 1"));
        } else {
            String requestHost = normalizeHost(StringUtils.hasText(forwardedHost) ? forwardedHost : host);
            if (StringUtils.hasText(requestHost) && !isLocalHost(requestHost)) {
                tenant = tenantMapper.selectList(Wrappers.<SysTenant>lambdaQuery()
                                .isNotNull(SysTenant::getDomain)
                                .eq(SysTenant::getStatus, 1))
                        .stream()
                        .filter(item -> requestHost.equals(normalizeHost(item.getDomain())))
                        .findFirst()
                        .orElse(null);
            }
        }

        if (!usable(tenant)) {
            tenant = tenantMapper.selectOne(Wrappers.<SysTenant>lambdaQuery()
                    .eq(SysTenant::getCode, DEFAULT_CODE)
                    .last("limit 1"));
        }
        if (tenant == null) {
            return new TenantBrandingView(DEFAULT_CODE, "山东宇硕化工有限公司", null, null, null);
        }
        return new TenantBrandingView(tenant.getCode(), tenant.getName(), tenant.getLogoUrl(),
                tenant.getThemeColor(), tenant.getDomain());
    }

    private static boolean usable(SysTenant tenant) {
        return tenant != null
                && Integer.valueOf(1).equals(tenant.getStatus())
                && (tenant.getExpireAt() == null || !tenant.getExpireAt().isBefore(LocalDate.now()));
    }

    static String normalizeHost(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String host = value.trim().toLowerCase();
        int scheme = host.indexOf("://");
        if (scheme >= 0) {
            host = host.substring(scheme + 3);
        }
        int slash = host.indexOf('/');
        if (slash >= 0) {
            host = host.substring(0, slash);
        }
        int colon = host.indexOf(':');
        if (colon >= 0) {
            host = host.substring(0, colon);
        }
        return host;
    }

    private static boolean isLocalHost(String host) {
        return "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host);
    }
}
