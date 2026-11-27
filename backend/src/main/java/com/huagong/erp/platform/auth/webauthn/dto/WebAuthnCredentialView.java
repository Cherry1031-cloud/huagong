package com.huagong.erp.platform.auth.webauthn.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record WebAuthnCredentialView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        LocalDateTime createdAt,
        LocalDateTime lastUsedAt
) {
}
