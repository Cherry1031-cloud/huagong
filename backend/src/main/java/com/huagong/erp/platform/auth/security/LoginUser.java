package com.huagong.erp.platform.auth.security;

import java.util.List;

/**
 * Authenticated user stored in the SecurityContext.
 */
public record LoginUser(
        Long id,
        String username,
        List<String> roles,
        Long deptId,
        DataScopeType dataScope,
        List<Long> customDeptIds,
        Long tenantId
) {
}
