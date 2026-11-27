package com.huagong.erp.platform.auth.webauthn.dto;

import java.util.Map;

public record WebAuthnOptionsView(String challengeId, Map<String, Object> publicKey) {
}
