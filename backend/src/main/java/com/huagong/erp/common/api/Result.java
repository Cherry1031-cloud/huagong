package com.huagong.erp.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.huagong.erp.common.exception.ErrorCode;
import lombok.Getter;
import org.slf4j.MDC;

import java.io.Serial;
import java.io.Serializable;

/**
 * Uniform API envelope, matching Soybean Admin: { code, msg, data }.
 * The HTTP status is always 200; business outcome is carried by {@code code}.
 */
@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Result<T> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final String TRACE_ID = "traceId";

    private final String code;
    private final String msg;
    private final T data;
    private final String traceId;

    private Result(String code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
        this.traceId = MDC.get(TRACE_ID);
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(ErrorCode.SUCCESS.getCode(), ErrorCode.SUCCESS.getMessage(), data);
    }

    public static Result<Void> success() {
        return success(null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String msg) {
        return new Result<>(errorCode.getCode(), msg, null);
    }

    public static <T> Result<T> fail(String code, String msg) {
        return new Result<>(code, msg, null);
    }
}
