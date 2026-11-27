package com.huagong.erp.platform.tenant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantBillingTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.huagong.erp.platform.tenant.service.TenantBillingService billingService;

    @Autowired
    private com.huagong.erp.platform.tenant.mapper.SysDunningMessageMapper dunningMessageMapper;

    private String platformToken;

    @BeforeEach
    void setUp() throws Exception {
        platformToken = login(null, "admin", "Admin@123");
    }

    @Test
    void payingBillExtendsExpiredTenant() throws Exception {
        String code = "p" + suffix();
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "计费租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Tenant@123",
                "status", 1,
                "expireAt", LocalDate.now().minusDays(1).toString()));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Tenant@123", "tenantCode", code))))
                .andExpect(jsonPath("$.code").value("A0403"));

        LocalDate start = LocalDate.now().plusMonths(1).withDayOfMonth(1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        String billId = postForId("/api/v1/system/tenants/" + tenantId + "/bills", Map.of(
                "periodStart", start.toString(),
                "periodEnd", end.toString(),
                "plan", "BASIC",
                "seats", 12,
                "remark", "续费"));

        mvc.perform(post("/api/v1/system/tenants/" + tenantId + "/bills")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodStart", start.toString(),
                                "periodEnd", end.toString(),
                                "plan", "BASIC",
                                "seats", 12))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/system/tenants/bills/" + billId + "/pay")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/system/tenants/bills/" + billId + "/void")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(jsonPath("$.code").value("A0409"));

        JsonNode bills = getJson("/api/v1/system/tenants/" + tenantId + "/bills").path("data");
        assertThat(bills.path("total").asInt()).isEqualTo(1);
        JsonNode bill = bills.path("records").get(0);
        assertThat(bill.path("amount").decimalValue()).isEqualByComparingTo("119");
        assertThat(bill.path("status").asText()).isEqualTo("PAID");
        assertThat(bill.path("paidAt").isNull()).isFalse();

        String tenantToken = login(code, "admin", "Tenant@123");
        assertThat(tenantToken).isNotBlank();

        JsonNode plans = getJson("/api/v1/system/tenants/plans").path("data");
        assertThat(plans.size()).isEqualTo(3);
    }

    @Test
    void autoRenewAndOverdueAreIdempotent() throws Exception {
        String code = "a" + suffix();
        LocalDate expireAt = LocalDate.now().plusDays(5);
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "自动续费租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Tenant@123",
                "status", 1,
                "autoRenew", true,
                "expireAt", expireAt.toString()));

        assertThat(billingService.autoRenew(LocalDate.now())).isEqualTo(1);
        assertThat(billingService.autoRenew(LocalDate.now())).isZero();

        JsonNode bills = getJson("/api/v1/system/tenants/" + tenantId + "/bills").path("data");
        JsonNode bill = bills.path("records").get(0);
        assertThat(bill.path("periodStart").asText()).isEqualTo(expireAt.plusDays(1).toString());
        assertThat(bill.path("remark").asText()).isEqualTo("自动续费");

        String overdueBillId = postForId("/api/v1/system/tenants/" + tenantId + "/bills", Map.of(
                "periodStart", LocalDate.now().minusMonths(2).withDayOfMonth(1).toString(),
                "periodEnd", LocalDate.now().minusMonths(1).withDayOfMonth(1).minusDays(1).toString(),
                "plan", "BASIC",
                "seats", 5));

        assertThat(billingService.markOverdue(LocalDate.now())).isGreaterThanOrEqualTo(1);

        JsonNode all = getJson("/api/v1/system/tenants/" + tenantId + "/bills").path("data");
        boolean overdueFound = false;
        for (JsonNode row : all.path("records")) {
            if (row.path("id").asText().equals(overdueBillId)) {
                overdueFound = true;
                assertThat(row.path("overdue").asBoolean()).isTrue();
                assertThat(row.path("notifiedAt").isNull()).isFalse();
            }
        }
        assertThat(overdueFound).isTrue();
    }

    @Test
    void dunningMessagesCanBeListedAndRetried() throws Exception {
        String code = "d" + suffix();
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "催缴租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Tenant@123",
                "status", 1));

        var message = new com.huagong.erp.platform.tenant.entity.SysDunningMessage();
        message.setTenantId(Long.valueOf(tenantId));
        message.setBillId(0L);
        message.setChannel(com.huagong.erp.platform.tenant.entity.SysDunningMessage.CHANNEL_EMAIL);
        message.setRecipient("finance@example.com");
        message.setContent("请及时支付");
        message.setStatus(com.huagong.erp.platform.tenant.entity.SysDunningMessage.STATUS_DEAD);
        message.setAttempts(5);
        message.setLastError("smtp timeout");
        message.setDeliveryStatus(com.huagong.erp.platform.tenant.entity.SysDunningMessage.DELIVERY_FAILED);
        dunningMessageMapper.insert(message);

        JsonNode page = getJson("/api/v1/system/tenants/" + tenantId + "/dunning").path("data");
        assertThat(page.path("total").asInt()).isEqualTo(1);
        JsonNode row = page.path("records").get(0);
        assertThat(row.path("status").asText()).isEqualTo("DEAD");
        assertThat(row.path("lastError").asText()).isEqualTo("smtp timeout");

        mvc.perform(post("/api/v1/system/tenants/dunning/" + message.getId() + "/retry")
                        .header(AUTH, "Bearer " + platformToken))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode retried = getJson("/api/v1/system/tenants/" + tenantId + "/dunning")
                .path("data").path("records").get(0);
        assertThat(retried.path("status").asText()).isEqualTo("PENDING");
        assertThat(retried.path("attempts").asInt()).isZero();
        assertThat(retried.hasNonNull("lastError")).isFalse();
    }

    private String login(String tenantCode, String username, String password) throws Exception {
        Map<String, Object> body = tenantCode == null
                ? Map.of("userName", username, "password", password)
                : Map.of("userName", username, "password", password, "tenantCode", tenantCode);
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
