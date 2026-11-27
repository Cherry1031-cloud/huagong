package com.huagong.erp.platform.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginResponse(String token, String refreshToken, Boolean mfaRequired, String mfaToken) {

    public static LoginResponse tokens(String token, String refreshToken) {
        return new LoginResponse(token, refreshToken, null, null);
    }

    public static LoginResponse mfaChallenge(String mfaToken) {
        return new LoginResponse(null, null, true, mfaToken);
    }
}
