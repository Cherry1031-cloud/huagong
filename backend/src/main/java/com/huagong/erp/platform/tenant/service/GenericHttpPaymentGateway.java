package com.huagong.erp.platform.tenant.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.tenant.entity.SysTenantPaymentOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Adapter for a generic HTTP payment provider. The provider receives
 * /orders JSON and returns {"payUrl": "...", "tradeNo": "..."}; callbacks are
 * signed with HMAC-SHA256 over orderNo|tradeNo|amount.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.payment.channel", havingValue = "generic")
public class GenericHttpPaymentGateway implements PaymentGateway {

    private final ObjectMapper objectMapper;

    @Value("${app.payment.secret:}")
    private String secret;

    @Value("${app.payment.gateway-url:}")
    private String gatewayUrl;

    @Value("${app.payment.merchant-id:}")
    private String merchantId;

    @Value("${app.payment.notify-base-url:}")
    private String notifyBaseUrl;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    @Override
    public String channel() {
        return "GENERIC";
    }

    @Override
    public String createPayUrl(SysTenantPaymentOrder order, String subject) {
        if (!StringUtils.hasText(gatewayUrl)) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "支付网关未配置");
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("merchantId", merchantId);
            body.put("orderNo", order.getOrderNo());
            body.put("amount", order.getAmount().toPlainString());
            body.put("subject", subject);
            body.put("notifyUrl", notifyBaseUrl + "/api/v1/public/payment/callback/generic");
            HttpRequest request = HttpRequest.newBuilder(URI.create(gatewayUrl))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 300) {
                throw new BizException(ErrorCode.INTERNAL_ERROR, "支付网关返回 " + response.statusCode());
            }
            JsonNode json = objectMapper.readTree(response.body());
            String payUrl = json.path("payUrl").asText("");
            if (!StringUtils.hasText(payUrl)) {
                throw new BizException(ErrorCode.INTERNAL_ERROR, "支付网关未返回支付地址");
            }
            return payUrl;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("payment gateway request failed", ex);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "支付网关请求失败");
        }
    }

    @Override
    public boolean verifyCallback(String orderNo, String tradeNo, String amount, String signature) {
        return StringUtils.hasText(secret)
                && PaymentSignature.verify(secret, orderNo, tradeNo, amount, signature);
    }
}
