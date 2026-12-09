package com.huagong.erp.common.exception;

import lombok.Getter;

/**
 * Application error codes. The success code is "0000" to match the
 * Soybean Admin request wrapper (VITE_SERVICE_SUCCESS_CODE).
 */
@Getter
public enum ErrorCode {

    SUCCESS("0000", "成功", 200),
    BAD_REQUEST("A0400", "请求参数不合法", 400),
    UNAUTHORIZED("A0401", "用户名或密码错误", 401),
    TOKEN_EXPIRED("9999", "登录已过期", 401),
    LOGOUT("8888", "登录状态已失效，请重新登录", 401),
    FORBIDDEN("A0403", "没有权限", 403),
    NOT_FOUND("A0404", "资源不存在", 404),
    METHOD_NOT_ALLOWED("A0405", "请求方法不支持", 405),
    CONFLICT("A0409", "数据冲突，请刷新后重试", 409),
    MFA_REQUIRED("A0411", "当前租户要求启用两步验证，请先在个人中心完成绑定", 403),
    MUST_CHANGE_PASSWORD("A0412", "首次登录或密码被重置，请先修改密码", 403),
    INTERNAL_ERROR("B0500", "系统繁忙，请稍后重试", 500);

    private final String code;
    private final String message;
    private final int httpStatus;

    ErrorCode(String code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }
}
