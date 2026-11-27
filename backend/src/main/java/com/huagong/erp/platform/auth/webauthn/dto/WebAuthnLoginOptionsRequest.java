package com.huagong.erp.platform.auth.webauthn.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WebAuthnLoginOptionsRequest(
        @NotBlank(message = "用户名不能为空") String userName,
        @Size(max = 50) String tenantCode
) {
}
