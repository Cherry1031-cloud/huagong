package com.huagong.erp.platform.auth.mfa.dto;

public record MfaSetupView(String secret, String otpauthUri, String qrCode, String issuer) {
}
