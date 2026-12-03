package com.huagong.erp.identity.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Response envelope shared with the monolith and frontend:
 * {@code {code, msg, data}}. HTTP status stays 200; the business outcome is
 * carried by {@code code} so client interceptors behave the same after the
 * gateway switch.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResult<T>(String code, String msg, T data) {

    public static <T> ApiResult<T> success(T data) {
        return new ApiResult<>(AuthErrorCodes.SUCCESS, "成功", data);
    }

    public static ApiResult<Void> success() {
        return success(null);
    }

    public static <T> ApiResult<T> fail(String code, String msg) {
        return new ApiResult<>(code, msg, null);
    }
}
