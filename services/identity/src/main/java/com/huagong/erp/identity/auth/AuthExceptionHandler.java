package com.huagong.erp.identity.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebInputException;

@RestControllerAdvice
public class AuthExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(AuthExceptionHandler.class);

    @ExceptionHandler(AuthException.class)
    public ApiResult<Void> handleAuth(AuthException ex) {
        log.warn("auth error: code={}, msg={}", ex.code(), ex.getMessage());
        return ApiResult.fail(ex.code(), ex.getMessage());
    }

    @ExceptionHandler(com.huagong.erp.identity.tenant.TenantProvisioningException.class)
    public ApiResult<Void> handleProvisioning(com.huagong.erp.identity.tenant.TenantProvisioningException ex) {
        log.error("tenant provisioning error in phase {}: {}", ex.phase(), ex.getMessage());
        return ApiResult.fail(AuthErrorCodes.INTERNAL_ERROR, ex.getMessage());
    }

    @ExceptionHandler(WebExchangeBindException.class)
    public ApiResult<Void> handleValidation(WebExchangeBindException ex) {
        String msg = ex.getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .orElse("请求参数不合法");
        return ApiResult.fail(AuthErrorCodes.BAD_REQUEST, msg);
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ApiResult<Void> handleInput(ServerWebInputException ex) {
        log.warn("bad request: {}", ex.getMessage());
        return ApiResult.fail(AuthErrorCodes.BAD_REQUEST, "请求参数不合法");
    }

    @ExceptionHandler(Exception.class)
    public ApiResult<Void> handleUnexpected(Exception ex) {
        log.error("unexpected auth failure", ex);
        return ApiResult.fail(AuthErrorCodes.INTERNAL_ERROR, "系统繁忙，请稍后重试");
    }
}
