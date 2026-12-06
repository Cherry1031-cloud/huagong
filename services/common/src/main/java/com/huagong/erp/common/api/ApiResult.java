package com.huagong.erp.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Envelope shared with the monolith and frontend: {code, msg, data}.
 * HTTP status stays 200 for business outcomes.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResult<T>(String code, String msg, T data) {

    public static <T> ApiResult<T> success(T data) {
        return new ApiResult<>(ErrorCodes.SUCCESS, "成功", data);
    }

    public static ApiResult<Void> success() {
        return success(null);
    }

    public static <T> ApiResult<T> fail(String code, String msg) {
        return new ApiResult<>(code, msg, null);
    }
}
