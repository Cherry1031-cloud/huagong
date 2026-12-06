package com.huagong.erp.common.api;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ApiResult<Void> handleBiz(BizException ex) {
        return ApiResult.fail(ex.code(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResult<Void> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .orElse("请求参数不合法");
        return ApiResult.fail(ErrorCodes.BAD_REQUEST, msg);
    }

    @ExceptionHandler(BindException.class)
    public ApiResult<Void> handleBind(BindException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .orElse("请求参数不合法");
        return ApiResult.fail(ErrorCodes.BAD_REQUEST, msg);
    }

    @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class})
    public ApiResult<Void> handleBadRequest(Exception ex) {
        log.warn("bad request: {}", ex.getMessage());
        return ApiResult.fail(ErrorCodes.BAD_REQUEST, "请求参数不合法");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ApiResult<Void> handleNotFound(NoResourceFoundException ex) {
        return ApiResult.fail(ErrorCodes.NOT_FOUND, "资源不存在");
    }

    @ExceptionHandler(Exception.class)
    public ApiResult<Void> handleUnexpected(Exception ex) {
        log.error("unexpected error", ex);
        return ApiResult.fail(ErrorCodes.INTERNAL_ERROR, "系统繁忙，请稍后重试");
    }
}
