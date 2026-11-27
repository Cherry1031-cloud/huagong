package com.huagong.erp.platform.tenant.service;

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
}
