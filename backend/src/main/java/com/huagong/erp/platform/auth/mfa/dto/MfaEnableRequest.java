package com.huagong.erp.platform.auth.mfa.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record MfaEnableRequest(
        @NotBlank(message = "动态验证码不能为空")
        @Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "动态验证码为 6 位数字")
        String code,
        @NotBlank(message = "密码不能为空") String password
) {
}
