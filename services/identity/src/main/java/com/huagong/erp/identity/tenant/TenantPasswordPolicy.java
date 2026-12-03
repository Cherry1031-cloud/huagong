package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.auth.AuthException;

/**
 * Same rules as the monolith's PasswordPolicy, applied before creating a
 * tenant administrator so a weak password never reaches the database.
 */
public final class TenantPasswordPolicy {

    private TenantPasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || password.length() < 8 || password.length() > 64) {
            throw AuthException.badRequest("密码长度必须为 8-64 位");
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            throw AuthException.badRequest("密码必须同时包含字母和数字");
        }
        if ("12345678".equals(password) || "password".equalsIgnoreCase(password)) {
            throw AuthException.badRequest("密码过于简单");
        }
    }
}
