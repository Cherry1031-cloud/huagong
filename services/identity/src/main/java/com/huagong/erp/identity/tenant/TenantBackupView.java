package com.huagong.erp.identity.tenant;

import java.time.LocalDateTime;

public record TenantBackupView(String schema, LocalDateTime createdAt, int tables) {
}
