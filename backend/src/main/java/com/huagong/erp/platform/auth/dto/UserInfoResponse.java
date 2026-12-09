package com.huagong.erp.platform.auth.dto;

import java.util.List;

public record UserInfoResponse(
        String userId,
        String userName,
        List<String> roles,
        List<String> buttons,
        boolean mustChangePassword,
        String tenantId,
        String tenantCode
) {
}
