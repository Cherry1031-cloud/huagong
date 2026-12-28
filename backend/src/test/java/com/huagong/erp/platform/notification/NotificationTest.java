package com.huagong.erp.platform.notification;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
class NotificationTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
        // Trigger alert refresh before marking all read so later refresh() calls do not
        // create new unread alerts from data left by other test classes.
        mvc.perform(get("/api/v1/notifications/unread-count")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/notifications/read-all")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void generatesAlertsAndTracksReadState() throws Exception {
        String suffix = suffix();
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "通知产品_" + suffix, "unit", "袋",
                "purchasePrice", new BigDecimal("5"),
                "safetyStock", new BigDecimal("10"), "status", 1));
        String warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "NT_" + suffix, "name", "通知仓_" + suffix, "status", 1));

        String stockInId = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "batchNo", "NT-B1",
                        "expiryDate", LocalDate.now().plusDays(5).toString(),
                        "quantity", new BigDecimal("2")))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "通知供应商_" + suffix, "status", 1));
        String orderId = postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "expectedDate", LocalDate.now().minusDays(3).toString(),
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("1"),
                        "unitPrice", new BigDecimal("5")))));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        long unread = getJson("/api/v1/notifications/unread-count").path("data").asLong();
        assertThat(unread).isGreaterThan(0);

        JsonNode lowStock = getJson("/api/v1/notifications",
                "type", "LOW_STOCK", "size", "50");
        JsonNode lowStockRecord = findByBizId(lowStock, productId);
        assertThat(lowStockRecord).isNotNull();
        assertThat(lowStockRecord.path("title").asText()).contains("库存预警");

        JsonNode batchAlerts = getJson("/api/v1/notifications",
                "type", "BATCH_EXPIRING", "size", "50");
        boolean hasBatch = false;
        for (JsonNode record : batchAlerts.path("data").path("records")) {
            if (record.path("title").asText().contains("NT-B1")) {
                hasBatch = true;
            }
        }
        assertThat(hasBatch).isTrue();

        JsonNode purchaseAlerts = getJson("/api/v1/notifications",
                "type", "PURCHASE_PENDING_RECEIPT", "size", "50");
        assertThat(findByBizId(purchaseAlerts, orderId)).isNotNull();

        JsonNode before = getJson("/api/v1/notifications", "type", "LOW_STOCK", "size", "50");
        getJson("/api/v1/notifications", "type", "LOW_STOCK", "size", "50");
        JsonNode after = getJson("/api/v1/notifications", "type", "LOW_STOCK", "size", "50");
        assertThat(after.path("data").path("total").asInt())
                .isEqualTo(before.path("data").path("total").asInt());

        String notificationId = lowStockRecord.path("id").asText();
        mvc.perform(post("/api/v1/notifications/" + notificationId + "/read")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        long afterOne = getJson("/api/v1/notifications/unread-count").path("data").asLong();
        assertThat(afterOne).isLessThan(unread);

        mvc.perform(post("/api/v1/notifications/read-all")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/notifications/unread-count").path("data").asLong()).isZero();
    }

    @Test
    void isolatesSharedNotificationReadStatePerUser() throws Exception {
        long bizId = Math.abs(UUID.randomUUID().getMostSignificantBits());
        jdbc.update("""
                INSERT INTO sys_notification
                    (id, tenant_id, type, title, content, biz_type, biz_id, level, read_flag, user_id)
                VALUES (?, 1, 'TEST_SHARED', '共享提醒', '共享通知内容', 'TEST', ?, 'INFO', 0, NULL)
                """, -bizId, bizId);

        String salesToken = login("sales01");
        long salesBefore = unread(salesToken);
        long adminBefore = unread(token);
        assertThat(salesBefore).isGreaterThan(0);

        mvc.perform(post("/api/v1/notifications/" + (-bizId) + "/read")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(unread(salesToken)).isEqualTo(salesBefore);
        assertThat(unread(token)).isEqualTo(adminBefore - 1);
    }

    @Test
    void generatesSalesReturnPendingNotification() throws Exception {
        String ticketNo = "AS_" + suffix();
        String id = postForId("/api/v1/sales/after-sales", Map.of(
                "ticketNo", ticketNo,
                "type", "RETURN",
                "status", "OPEN",
                "description", "通知测试退货"));

        JsonNode page = getJson("/api/v1/notifications",
                "type", "SALES_RETURN_PENDING", "size", "50");
        JsonNode record = findByBizId(page, id);
        assertThat(record).isNotNull();
        assertThat(record.path("title").asText()).contains(ticketNo);
    }

    private long unread(String bearer) throws Exception {
        String response = mvc.perform(get("/api/v1/notifications/unread-count")
                        .header(AUTH, "Bearer " + bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asLong();
    }

    private String login(String username) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", "Admin@123"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode findByBizId(JsonNode page, String bizId) {
        for (JsonNode record : page.path("data").path("records")) {
            if (bizId.equals(record.path("bizId").asText())) {
                return record;
            }
        }
        return null;
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url, String... params) throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
