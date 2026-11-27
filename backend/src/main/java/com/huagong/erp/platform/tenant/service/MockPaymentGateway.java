package com.huagong.erp.platform.tenant.service;

import com.huagong.erp.platform.tenant.entity.SysTenantPaymentOrder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Development/test gateway. The payment page is external to this backend; the
 * caller posts a signed callback to simulate a successful payment.
 */
@Service
@ConditionalOnProperty(name = "app.payment.channel", havingValue = "mock")
public class MockPaymentGateway implements PaymentGateway {

    @Value("${app.payment.secret:mock-secret}")
    private String secret;

    @Value("${app.payment.mock-pay-url:http://localhost:9527/pay/mock}")
    private String payUrl;

    @Override
    public String channel() {
        return "MOCK";
    }

    @Override
    public String createPayUrl(SysTenantPaymentOrder order, String subject) {
        return payUrl + "?orderNo=" + URLEncoder.encode(order.getOrderNo(), StandardCharsets.UTF_8)
                + "&amount=" + order.getAmount().toPlainString()
                + "&subject=" + URLEncoder.encode(subject == null ? "" : subject, StandardCharsets.UTF_8);
    }

    @Override
    public boolean verifyCallback(String orderNo, String tradeNo, String amount, String signature) {
        return StringUtils.hasText(secret) && PaymentSignature.verify(secret, orderNo, tradeNo, amount, signature);
    }

    @Override
    public ChargeResult charge(SysTenantPaymentOrder order, String subject, String customerId) {
        return ChargeResult.success("MOCKAUTO" + order.getOrderNo());
    }
}
