package com.huagong.erp.identity.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "用户名不能为空") String userName,
        @NotBlank(message = "密码不能为空") String password,
        @Size(max = 50) String tenantCode,
        Boolean rememberMe
) {
}
