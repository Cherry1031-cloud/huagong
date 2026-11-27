package com.huagong.erp.platform.tenant.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.CurrentUser;

/**
 * Only the platform super administrator may operate across tenants.
 */
public final class TenantAccess {

    private TenantAccess() {
    }

    public static void requirePlatform() {
        if (TenantContext.getOrDefault() != TenantContext.DEFAULT_TENANT_ID) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有平台租户可以执行此操作");
        }
        if (!CurrentUser.require().roles().contains("R_SUPER")) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有平台超级管理员可以执行此操作");
        }
    }
}
