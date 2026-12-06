package com.huagong.erp.common.api;

public class BizException extends RuntimeException {

    private final String code;

    public BizException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static BizException badRequest(String message) {
        return new BizException(ErrorCodes.BAD_REQUEST, message);
    }

    public static BizException unauthorized(String message) {
        return new BizException(ErrorCodes.UNAUTHORIZED, message);
    }

    public static BizException forbidden(String message) {
        return new BizException(ErrorCodes.FORBIDDEN, message);
    }

    public static BizException notFound(String message) {
        return new BizException(ErrorCodes.NOT_FOUND, message);
    }

    public static BizException conflict(String message) {
        return new BizException(ErrorCodes.CONFLICT, message);
    }
}
