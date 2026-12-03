package com.huagong.erp.identity.tenant;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings shared by tenant schema provisioning, migration and
 * runtime routing. The URL template contains a single {@code %s} placeholder
 * for the schema name.
 */
@ConfigurationProperties(prefix = "identity.tenant-db")
public record TenantDbProperties(
        String urlTemplate,
        String username,
        String password,
        int maxPoolSize
) {

    private static final String DEFAULT_URL_TEMPLATE =
            "jdbc:mysql://localhost:3306/%s?useUnicode=true&characterEncoding=utf8"
                    + "&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false";

    public TenantDbProperties {
        urlTemplate = isBlank(urlTemplate) ? DEFAULT_URL_TEMPLATE : urlTemplate;
        username = username == null ? "root" : username;
        password = password == null ? "" : password;
        maxPoolSize = maxPoolSize <= 0 ? 5 : maxPoolSize;
    }

    public String jdbcUrl(String schemaName) {
        if (!urlTemplate.contains("%s")) {
            throw new IllegalStateException("identity.tenant-db.url-template must contain %s");
        }
        return String.format(urlTemplate, schemaName);
    }

    /**
     * Server-level URL (no database) used for CREATE/DROP DATABASE and
     * cross-schema copy operations.
     */
    public String serverJdbcUrl() {
        return jdbcUrl("");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
