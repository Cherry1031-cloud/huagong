package com.huagong.erp.platform.tenant.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.tenant.entity.SysTenantPaymentOrder;

public interface PaymentGateway {

    String channel();

    /**
     * Creates a hosted payment session and returns its URL.
     */
    String createPayUrl(SysTenantPaymentOrder order, String subject);

    /**
     * Verifies the provider callback signature over orderNo|tradeNo|amount.
     */
    boolean verifyCallback(String orderNo, String tradeNo, String amount, String signature);

    /**
     * Off-session charge using the provider-side mandate referenced by
     * {@code customerId}. Implementations should be idempotent per orderNo.
     */
    default ChargeResult charge(SysTenantPaymentOrder order, String subject, String customerId) {
        throw new BizException(ErrorCode.BAD_REQUEST, "当前支付渠道不支持自动扣款");
    }
}
