package com.huagong.erp.identity.auth;

/**
 * Business codes aligned with the monolith's ErrorCode so the frontend sees
 * identical values before and after the auth cutover.
 */
public final class AuthErrorCodes {

    public static final String SUCCESS = "0000";
    public static final String BAD_REQUEST = "A0400";
    public static final String UNAUTHORIZED = "A0401";
    public static final String FORBIDDEN = "A0403";
    public static final String NOT_FOUND = "A0404";
    public static final String CONFLICT = "A0409";
    public static final String LOGOUT = "8888";
    public static final String INTERNAL_ERROR = "B0500";

    private AuthErrorCodes() {
    }
}
