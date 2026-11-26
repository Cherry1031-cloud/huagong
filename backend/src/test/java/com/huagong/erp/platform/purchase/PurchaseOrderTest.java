package com.huagong.erp.platform.purchase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PurchaseOrderTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String supplierId;
    private String productId;
    private String warehouseId;

    @BeforeEach
    void setUp() throws Exception {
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

        supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "测试供应商_" + suffix(), "contact", "王五", "status", 1));
        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "采购测试品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("20"), "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "PW_" + suffix(), "name", "采购仓", "status", 1));
    }

    @Test
    void createsConfirmsAndReceivesPurchaseOrder() throws Exception {
        String orderId = createOrder(new BigDecimal("10"));

        JsonNode detail = getJson("/api/v1/purchase/orders/" + orderId);
        assertThat(detail.path("data").path("code").asText()).startsWith("CG");
        assertThat(detail.path("data").path("status").asText()).isEqualTo("DRAFT");
        assertThat(detail.path("data").path("supplierName").asText()).startsWith("测试供应商_");
        assertThat(detail.path("data").path("totalQuantity").decimalValue()).isEqualByComparingTo("10");
        assertThat(detail.path("data").path("totalAmount").decimalValue()).isEqualByComparingTo("200");

        confirm(orderId);
        String stockInCode = receive(orderId);
        assertThat(stockInCode).startsWith("RK");

        JsonNode received = getJson("/api/v1/purchase/orders/" + orderId);
        assertThat(received.path("data").path("status").asText()).isEqualTo("RECEIVED");
        assertThat(received.path("data").path("stockInCode").asText()).isEqualTo(stockInCode);
        assertThat(stockQuantity()).isEqualByComparingTo("10");

        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", warehouseId))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(delete("/api/v1/purchase/suppliers/" + supplierId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void cancelsOrderAndBlocksReceive() throws Exception {
        String orderId = createOrder(new BigDecimal("3"));
        confirm(orderId);
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/cancel")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode cancelled = getJson("/api/v1/purchase/orders/" + orderId);
        assertThat(cancelled.path("data").path("status").asText()).isEqualTo("CANCELLED");
        assertThat(stockQuantity()).isEqualByComparingTo("0");

        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", warehouseId))))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void onlyDraftOrdersCanBeEditedOrDeleted() throws Exception {
        String orderId = createOrder(new BigDecimal("2"));
        confirm(orderId);

        mvc.perform(delete("/api/v1/purchase/orders/" + orderId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));

        String draftId = createOrder(new BigDecimal("1"));
        mvc.perform(delete("/api/v1/purchase/orders/" + draftId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(get("/api/v1/purchase/orders/" + draftId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0404"));
    }

    private String createOrder(BigDecimal quantity) throws Exception {
        return postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", quantity,
                        "unitPrice", new BigDecimal("20")))));
    }

    private void confirm(String orderId) throws Exception {
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String receive(String orderId) throws Exception {
        String response = mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", warehouseId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private BigDecimal stockQuantity() throws Exception {
        JsonNode page = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        JsonNode records = page.path("data").path("records");
        if (records.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return records.get(0).path("quantity").decimalValue();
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
