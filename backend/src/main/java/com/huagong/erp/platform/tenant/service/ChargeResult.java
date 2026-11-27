package com.huagong.erp.platform.tenant.service;

/**
 * Result of an off-session charge. PENDING means the provider accepted the
 * request and will confirm asynchronously via the normal payment callback.
 */
public record ChargeResult(String status, String tradeNo, String message) {

    public static final String SUCCESS = "SUCCESS";
    public static final String PENDING = "PENDING";
    public static final String FAILED = "FAILED";

    public static ChargeResult success(String tradeNo) {
        return new ChargeResult(SUCCESS, tradeNo, null);
    }

    public static ChargeResult pending(String tradeNo) {
        return new ChargeResult(PENDING, tradeNo, null);
    }

    public static ChargeResult failed(String message) {
        return new ChargeResult(FAILED, null, message);
    }
}
