package com.huagong.erp.platform.auth.mfa.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MfaDisableRequest(
        @NotBlank(message = "密码不能为空") String password,
        @NotBlank(message = "动态验证码不能为空") @Size(max = 32) String code
) {
}
