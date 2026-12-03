package com.huagong.erp.identity.auth;

/**
 * Business failure that must be rendered with HTTP 200 and a business code,
 * matching the monolith envelope.
 */
public class AuthException extends RuntimeException {

    private final String code;

    public AuthException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static AuthException unauthorized() {
        return new AuthException(AuthErrorCodes.UNAUTHORIZED, "用户名或密码错误");
    }

    public static AuthException unauthorized(String message) {
        return new AuthException(AuthErrorCodes.UNAUTHORIZED, message);
    }

    public static AuthException forbidden(String message) {
        return new AuthException(AuthErrorCodes.FORBIDDEN, message);
    }

    public static AuthException badRequest(String message) {
        return new AuthException(AuthErrorCodes.BAD_REQUEST, message);
    }

    public static AuthException conflict(String message) {
        return new AuthException(AuthErrorCodes.CONFLICT, message);
    }

    public static AuthException notFound(String message) {
        return new AuthException(AuthErrorCodes.NOT_FOUND, message);
    }

    public static AuthException logout() {
        return new AuthException(AuthErrorCodes.LOGOUT, "登录状态已失效，请重新登录");
    }
}
