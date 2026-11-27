package com.huagong.erp.platform.openapi.security;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class OpenApiContext {

    private OpenApiContext() {
    }

    public static ApiKeyPrincipal require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof ApiKeyPrincipal principal)) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "API Key 无效");
        }
        return principal;
    }

    public static void requireScope(String scope) {
        if (!require().hasScope(scope)) {
            throw new BizException(ErrorCode.FORBIDDEN, "缺少接口权限：" + scope);
        }
    }
}
