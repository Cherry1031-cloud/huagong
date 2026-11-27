package com.huagong.erp.platform.auth.mfa.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MfaVerifyRequest(
        @NotBlank(message = "登录凭证不能为空") String mfaToken,
        @NotBlank(message = "动态验证码不能为空") @Size(max = 32) String code
) {
}
