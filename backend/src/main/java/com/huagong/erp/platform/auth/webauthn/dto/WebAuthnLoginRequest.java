package com.huagong.erp.platform.auth.webauthn.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record WebAuthnLoginRequest(
        @NotBlank(message = "challengeId 不能为空") String challengeId,
        @NotNull(message = "credential 不能为空") Map<String, Object> credential,
        Boolean rememberMe
) {
}
