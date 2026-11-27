package com.huagong.erp.platform.auth.security;

import com.huagong.erp.common.exception.BizException;

public final class PasswordPolicy {

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || password.length() < 8 || password.length() > 64) {
            throw BizException.badRequest("密码长度必须为 8-64 位");
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            throw BizException.badRequest("密码必须同时包含字母和数字");
        }
        if ("12345678".equals(password) || "password".equalsIgnoreCase(password)) {
            throw BizException.badRequest("密码过于简单");
        }
    }
}
