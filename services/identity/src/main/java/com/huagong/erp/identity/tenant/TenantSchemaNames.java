package com.huagong.erp.identity.tenant;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Naming rules for tenant schemas and their backups. Everything is derived
 * from the tenant id or an existing schema name, never from raw user input.
 */
public final class TenantSchemaNames {

    public static final String TENANT_PREFIX = "tenant_";
    public static final String BACKUP_MARKER = "__bak_";
    public static final String SAFETY_MARKER = "__safety_";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final String IDENTIFIER = "[A-Za-z0-9_]+";

    private TenantSchemaNames() {
    }

    public static String forTenant(long tenantId) {
        return TENANT_PREFIX + tenantId;
    }

    public static boolean isTenantSchema(String name) {
        return name != null && name.matches("tenant_\\d+");
    }

    public static boolean isIdentifier(String name) {
        return name != null && name.matches(IDENTIFIER);
    }

    public static String backupFor(String tenantSchema, LocalDateTime timestamp) {
        return tenantSchema + BACKUP_MARKER + STAMP.format(timestamp);
    }

    public static String safetyFor(String tenantSchema, LocalDateTime timestamp) {
        return tenantSchema + SAFETY_MARKER + STAMP.format(timestamp);
    }

    public static boolean isBackupOf(String candidate, String tenantSchema) {
        return candidate != null
                && candidate.matches(java.util.regex.Pattern.quote(tenantSchema)
                + java.util.regex.Pattern.quote(BACKUP_MARKER) + "\\d{17}");
    }

    public static boolean isSafetyOf(String candidate, String tenantSchema) {
        return candidate != null
                && candidate.matches(java.util.regex.Pattern.quote(tenantSchema)
                + java.util.regex.Pattern.quote(SAFETY_MARKER) + "\\d{17}");
    }

    public static LocalDateTime backupTimestamp(String schemaName) {
        int index = schemaName.lastIndexOf('_');
        if (index < 0 || index + 1 >= schemaName.length()) {
            return null;
        }
        try {
            return LocalDateTime.parse(schemaName.substring(index + 1), STAMP);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
