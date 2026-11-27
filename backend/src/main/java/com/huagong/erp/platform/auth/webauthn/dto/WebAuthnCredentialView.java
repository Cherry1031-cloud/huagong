package com.huagong.erp.platform.auth.webauthn.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record WebAuthnCredentialView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        LocalDateTime createdAt,
        LocalDateTime lastUsedAt
) {
}
