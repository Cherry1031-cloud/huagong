package com.huagong.erp.platform.auth.webauthn.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record WebAuthnRegisterRequest(
        @NotBlank(message = "challengeId 不能为空") String challengeId,
        @Size(max = 100) String name,
        @NotNull(message = "credential 不能为空") Map<String, Object> credential
) {
}
