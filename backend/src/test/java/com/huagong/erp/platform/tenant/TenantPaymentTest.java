package com.huagong.erp.platform.tenant;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.payment.channel=mock",
        "app.payment.secret=test-payment-secret"
})
@AutoConfigureMockMvc
@Transactional
class TenantPaymentTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.huagong.erp.platform.tenant.service.TenantAutoChargeService autoChargeService;

    @Autowired
    private com.huagong.erp.platform.tenant.mapper.SysTenantPaymentOrderMapper orderMapper;

    @Test
    void mockGatewayPaysBillAndIsIdempotent() throws Exception {
        String platformToken = login(null, "admin", "Admin@123");
        String code = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "在线支付租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Admin@123",
                "status", 1), platformToken);

        LocalDate start = LocalDate.now().plusMonths(1).withDayOfMonth(1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        String billId = postForId("/api/v1/system/tenants/" + tenantId + "/bills", Map.of(
                "periodStart", start.toString(),
                "periodEnd", end.toString(),
                "plan", "STANDARD",
                "seats", 50), platformToken);

        mvc.perform(post("/api/v1/billing/bills/" + billId + "/payment-order")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(jsonPath("$.code").value("0000"));

        String tenantToken = login(code, "admin", "Admin@123");
        JsonNode mine = getJson("/api/v1/billing/my/bills", tenantToken);
        assertThat(mine.path("total").asInt()).isEqualTo(1);
        assertThat(mine.path("records").get(0).path("id").asText()).isEqualTo(billId);
        assertThat(mine.path("records").get(0).path("status").asText()).isEqualTo("UNPAID");

        String orderResponse = mvc.perform(post("/api/v1/billing/bills/" + billId + "/payment-order")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        JsonNode order = objectMapper.readTree(orderResponse).path("data");
        String orderNo = order.path("orderNo").asText();
        assertThat(order.path("payUrl").asText()).contains("orderNo=");

        String repeatResponse = mvc.perform(post("/api/v1/billing/bills/" + billId + "/payment-order")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(repeatResponse).path("data").path("orderNo").asText())
                .isEqualTo(orderNo);

        String amount = "199.00";
        String signature = sign(orderNo + "|" + "TRADE-1" + "|" + amount);
        mvc.perform(post("/api/v1/public/payment/callback/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Payment-Signature", signature)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderNo", orderNo, "tradeNo", "TRADE-1", "amount", amount))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode bills = getJson("/api/v1/system/tenants/" + tenantId + "/bills", platformToken);
        assertThat(bills.path("records").get(0).path("status").asText()).isEqualTo("PAID");

        mvc.perform(post("/api/v1/public/payment/callback/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Payment-Signature", signature)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderNo", orderNo, "tradeNo", "TRADE-1", "amount", amount))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/public/payment/callback/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Payment-Signature", "bad")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderNo", orderNo, "tradeNo", "TRADE-2", "amount", amount))))
                .andExpect(jsonPath("$.code").value("A0403"));
    }

    @Test
    void autoChargePaysDueBillOnce() throws Exception {
        String platformToken = login(null, "admin", "Admin@123");
        String code = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "自动扣款租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Admin@123",
                "autoRenew", true,
                "autoCharge", true,
                "paymentCustomerId", "cust-" + suffix(),
                "status", 1), platformToken);

        LocalDate start = LocalDate.now().plusMonths(2).withDayOfMonth(1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        String billId = postForId("/api/v1/system/tenants/" + tenantId + "/bills", Map.of(
                "periodStart", start.toString(),
                "periodEnd", end.toString(),
                "plan", "STANDARD",
                "seats", 10), platformToken);

        assertThat(autoChargeService.chargeDue()).isGreaterThanOrEqualTo(1);
        assertThat(autoChargeService.chargeDue()).isZero();

        JsonNode bills = getJson("/api/v1/system/tenants/" + tenantId + "/bills", platformToken);
        assertThat(bills.path("records").get(0).path("status").asText()).isEqualTo("PAID");
        var orders = orderMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers
                        .<com.huagong.erp.platform.tenant.entity.SysTenantPaymentOrder>lambdaQuery()
                        .eq(com.huagong.erp.platform.tenant.entity.SysTenantPaymentOrder::getBillId,
                                Long.valueOf(billId)));
        assertThat(orders).anyMatch(order -> Integer.valueOf(1).equals(order.getAutoCharge())
                && "PAID".equals(order.getStatus()));
    }

    @Test
    void autoChargeSkipsTenantsThatDidNotOptIn() throws Exception {
        String platformToken = login(null, "admin", "Admin@123");
        String code = "n" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "未开启扣款_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Admin@123",
                "autoRenew", true,
                "status", 1), platformToken);

        LocalDate start = LocalDate.now().plusMonths(3).withDayOfMonth(1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        postForId("/api/v1/system/tenants/" + tenantId + "/bills", Map.of(
                "periodStart", start.toString(),
                "periodEnd", end.toString(),
                "plan", "BASIC",
                "seats", 10), platformToken);

        assertThat(autoChargeService.chargeDue()).isZero();

        JsonNode bills = getJson("/api/v1/system/tenants/" + tenantId + "/bills", platformToken);
        assertThat(bills.path("records").get(0).path("status").asText()).isEqualTo("UNPAID");
    }

    @Test
    void autoChargeRequiresAutoRenew() throws Exception {
        String platformToken = login(null, "admin", "Admin@123");
        mvc.perform(post("/api/v1/system/tenants")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "x" + suffix(),
                                "name", "非法自动扣款",
                                "autoCharge", true,
                                "paymentCustomerId", "cust-1",
                                "status", 1))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private String login(String tenantCode, String username, String password) throws Exception {
        Map<String, Object> body = tenantCode == null
                ? Map.of("userName", username, "password", password)
                : Map.of("userName", username, "password", password, "tenantCode", tenantCode);
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private String postForId(String url, Map<String, Object> body, String token) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url, String token) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private static String sign(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        byte[] key = MessageDigest.getInstance("SHA-256")
                .digest("test-payment-secret".getBytes(StandardCharsets.UTF_8));
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
