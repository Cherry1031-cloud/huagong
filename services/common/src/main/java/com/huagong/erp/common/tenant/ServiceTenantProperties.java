package com.huagong.erp.common.tenant;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Per-service tenant database settings. SHARED tenants use `shared-url`;
 * SCHEMA tenants use `url-template` with `tenant_<id>_<service>`.
 */
@ConfigurationProperties(prefix = "service.tenant")
public record ServiceTenantProperties(
        String serviceName,
        String sharedUrl,
        String sharedUsername,
        String sharedPassword,
        String urlTemplate,
        String username,
        String password,
        String adminUrl,
        int maxPoolSize
) {

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/%s?useUnicode=true&characterEncoding=utf8"
                    + "&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false";

    public ServiceTenantProperties {
        serviceName = serviceName == null ? "" : serviceName.trim();
        sharedUrl = isBlank(sharedUrl) ? String.format(DEFAULT_URL, "huagong_erp") : sharedUrl;
        urlTemplate = isBlank(urlTemplate) ? DEFAULT_URL : urlTemplate;
        username = username == null ? "root" : username;
        password = password == null ? "" : password;
        sharedUsername = isBlank(sharedUsername) ? username : sharedUsername;
        sharedPassword = sharedPassword == null ? password : sharedPassword;
        maxPoolSize = maxPoolSize <= 0 ? 5 : maxPoolSize;
    }

    public String requireServiceName() {
        if (serviceName.isBlank()) {
            throw new IllegalStateException("service.tenant.service-name is required");
        }
        if (!serviceName.matches("[a-z0-9_]+")) {
            throw new IllegalStateException("invalid service name: " + serviceName);
        }
        return serviceName;
    }

    public String schemaName(long tenantId) {
        return "tenant_" + tenantId + "_" + requireServiceName();
    }

    public String tenantUrl(String schemaName) {
        return String.format(urlTemplate, schemaName);
    }

    public String serverUrl() {
        if (!isBlank(adminUrl)) {
            return adminUrl;
        }
        return String.format(urlTemplate, "");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
