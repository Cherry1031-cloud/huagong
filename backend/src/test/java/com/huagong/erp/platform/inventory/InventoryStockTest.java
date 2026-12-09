package com.huagong.erp.platform.inventory;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InventoryStockTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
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

        productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "库存测试品_" + suffix(),
                "unit", "袋",
                "purchasePrice", new BigDecimal("100"),
                "salePrice", new BigDecimal("150"),
                "status", 1));
        warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "WH_" + suffix(),
                "name", "库存测试仓",
                "status", 1));
    }

    @Test
    void stockInThenStockOutUpdatesBalanceAndLedger() throws Exception {
        String stockInId = createStockIn(new BigDecimal("100"));
        confirm("/api/v1/inventory/stock-ins", stockInId);

        assertThat(stockQuantity()).isEqualByComparingTo("100");

        JsonNode transactions = getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseId);
        assertThat(transactions.path("data").path("total").asInt()).isEqualTo(1);
        JsonNode inbound = transactions.path("data").path("records").get(0);
        assertThat(inbound.path("direction").asText()).isEqualTo("IN");
        assertThat(inbound.path("bizType").asText()).isEqualTo("STOCK_IN");
        assertThat(inbound.path("bizNo").asText()).startsWith("RK");
        assertThat(inbound.path("beforeQty").decimalValue()).isEqualByComparingTo("0");
        assertThat(inbound.path("afterQty").decimalValue()).isEqualByComparingTo("100");

        String stockOutId = createStockOut(new BigDecimal("30"));
        confirm("/api/v1/inventory/stock-outs", stockOutId);
        assertThat(stockQuantity()).isEqualByComparingTo("70");

        JsonNode after = getJson("/api/v1/inventory/transactions",
                "productId", productId, "warehouseId", warehouseId);
        assertThat(after.path("data").path("total").asInt()).isEqualTo(2);

        mvc.perform(get("/api/v1/inventory/stock-ins/" + stockInId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void stockInAndOutMaintainLocationBalance() throws Exception {
        String locationId = postForId("/api/v1/inventory/locations", Map.of(
                "warehouseId", warehouseId, "code", "LOC_" + suffix(),
                "name", "库位测试", "status", 1));
        String stockIn = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId, "locationId", locationId,
                "items", List.of(Map.of(
                        "productId", productId, "quantity", new BigDecimal("5")))));
        confirm("/api/v1/inventory/stock-ins", stockIn);

        JsonNode locationStock = getJson("/api/v1/inventory/location-stock",
                "warehouseId", warehouseId, "locationId", locationId).path("data");
        assertThat(locationStock.get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("5");

        String stockOut = postForId("/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseId, "locationId", locationId,
                "items", List.of(Map.of(
                        "productId", productId, "quantity", new BigDecimal("2")))));
        confirm("/api/v1/inventory/stock-outs", stockOut);
        JsonNode after = getJson("/api/v1/inventory/location-stock",
                "warehouseId", warehouseId, "locationId", locationId).path("data");
        assertThat(after.get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("3");
    }

    @Test
    void serialNumbersTraceInboundAndOutboundCustomer() throws Exception {
        String suffix = suffix();
        String serialA = "SN-A-" + suffix;
        String serialB = "SN-B-" + suffix;
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "序列号客户_" + suffix, "status", 1));
        String stockIn = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("2"),
                        "serialNos", List.of(serialA, serialB)))));
        confirm("/api/v1/inventory/stock-ins", stockIn);

        JsonNode inbound = getJson("/api/v1/inventory/trace/serial",
                "serialNo", serialA).path("data");
        assertThat(inbound.path("status").asText()).isEqualTo("IN_STOCK");
        assertThat(inbound.path("stockInCode").asText()).startsWith("RK");
        assertThat(inbound.path("customerName").asText("")).isEmpty();

        String stockOut = postForId("/api/v1/inventory/stock-outs", Map.of(
                "warehouseId", warehouseId,
                "customerId", customerId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", BigDecimal.ONE,
                        "serialNos", List.of(serialA)))));
        confirm("/api/v1/inventory/stock-outs", stockOut);

        JsonNode outbound = getJson("/api/v1/inventory/trace/serial",
                "serialNo", serialA).path("data");
        assertThat(outbound.path("status").asText()).isEqualTo("OUTBOUND");
        assertThat(outbound.path("stockOutCode").asText()).startsWith("CK");
        assertThat(outbound.path("customerName").asText()).startsWith("序列号客户_");

        JsonNode stillInStock = getJson("/api/v1/inventory/trace/serial",
                "serialNo", serialB).path("data");
        assertThat(stillInStock.path("status").asText()).isEqualTo("IN_STOCK");
    }

    @Test
    void locationUpbinPickAndMoveAdjustBalances() throws Exception {
        String locationA = postForId("/api/v1/inventory/locations", Map.of(
                "warehouseId", warehouseId, "code", "LA_" + suffix(),
                "name", "一号库位", "status", 1));
        String locationB = postForId("/api/v1/inventory/locations", Map.of(
                "warehouseId", warehouseId, "code", "LB_" + suffix(),
                "name", "二号库位", "status", 1));
        String stockIn = createStockIn(new BigDecimal("10"));
        confirm("/api/v1/inventory/stock-ins", stockIn);

        postForId("/api/v1/inventory/location-stock/upbin", Map.of(
                "productId", productId, "warehouseId", warehouseId,
                "toLocationId", locationA, "quantity", new BigDecimal("4")));
        assertThat(locationQuantity(locationA)).isEqualByComparingTo("4");

        postForId("/api/v1/inventory/location-stock/pick", Map.of(
                "productId", productId, "warehouseId", warehouseId,
                "fromLocationId", locationA, "quantity", BigDecimal.ONE));
        assertThat(locationQuantity(locationA)).isEqualByComparingTo("3");

        postForId("/api/v1/inventory/location-stock/move", Map.of(
                "productId", productId, "warehouseId", warehouseId,
                "fromLocationId", locationA, "toLocationId", locationB,
                "quantity", new BigDecimal("2")));
        assertThat(locationQuantity(locationA)).isEqualByComparingTo("1");
        assertThat(locationQuantity(locationB)).isEqualByComparingTo("2");

        mvc.perform(post("/api/v1/inventory/location-stock/upbin")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", productId, "warehouseId", warehouseId,
                                "toLocationId", locationB, "quantity", new BigDecimal("8")))))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stockQuantity()).isEqualByComparingTo("10");
    }

    @Test
    void inventoryDocumentsAreScopedByCompany() throws Exception {
        String companyB = postForId("/api/v1/system/companies", Map.of(
                "code", "B_" + suffix(), "name", "库存乙公司", "status", 1,
                "isDefault", false));
        String warehouseB = mvc.perform(post("/api/v1/inventory/warehouses")
                        .header(AUTH, "Bearer " + token)
                        .header("X-Company-Id", companyB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "WHB_" + suffix(), "name", "乙公司仓", "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();

        String stockIn = mvc.perform(post("/api/v1/inventory/stock-ins")
                        .header(AUTH, "Bearer " + token)
                        .header("X-Company-Id", companyB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", objectMapper.readTree(warehouseB).path("data").asText(),
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", BigDecimal.ONE))))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String stockInId = objectMapper.readTree(stockIn).path("data").asText();
        assertThat(stockInId).isNotBlank();
        String stockInCode = getJson("/api/v1/inventory/stock-ins/" + stockInId)
                .path("data").path("code").asText();

        JsonNode companyBPage = getJsonWithCompany("/api/v1/inventory/stock-ins",
                companyB, "keyword", stockInCode);
        assertThat(companyBPage.path("data").path("total").asLong()).isEqualTo(1);

        JsonNode companies = getJson("/api/v1/system/companies", "tenantId", "1");
        String defaultCompany = null;
        for (JsonNode row : companies.path("data")) {
            if (row.path("default").asBoolean() || row.path("isDefault").asBoolean()) {
                defaultCompany = row.path("id").asText();
            }
        }
        assertThat(defaultCompany).isNotBlank();
        JsonNode defaultPage = getJsonWithCompany("/api/v1/inventory/stock-ins",
                defaultCompany, "keyword", stockInCode);
        assertThat(defaultPage.path("data").path("total").asLong()).isZero();
    }

    @Test
    void manualStockOutEnforcesCustomerCreditLimit() throws Exception {
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "信用客户_" + suffix(), "status", 1,
                "creditLimit", new BigDecimal("100")));
        String stockInId = createStockIn(new BigDecimal("5"));
        confirm("/api/v1/inventory/stock-ins", stockInId);

        String response = mvc.perform(post("/api/v1/inventory/stock-outs")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "customerId", customerId,
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", BigDecimal.ONE,
                                        "unitPrice", new BigDecimal("150")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String stockOutId = objectMapper.readTree(response).path("data").asText();

        JsonNode detail = getJson("/api/v1/inventory/stock-outs/" + stockOutId).path("data");
        assertThat(detail.path("customerName").asText()).startsWith("信用客户_");

        mvc.perform(post("/api/v1/inventory/stock-outs/" + stockOutId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stockQuantity()).isEqualByComparingTo("5");
    }

    @Test
    void rejectsOverStockOutAndKeepsBalance() throws Exception {
        String stockInId = createStockIn(new BigDecimal("20"));
        confirm("/api/v1/inventory/stock-ins", stockInId);

        String tooMuch = createStockOut(new BigDecimal("21"));
        mvc.perform(post("/api/v1/inventory/stock-outs/" + tooMuch + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stockQuantity()).isEqualByComparingTo("20");

        String draft = createStockOut(new BigDecimal("5"));
        mvc.perform(post("/api/v1/inventory/stock-outs/" + draft + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(stockQuantity()).isEqualByComparingTo("15");

        mvc.perform(post("/api/v1/inventory/stock-outs/" + draft + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        assertThat(stockQuantity()).isEqualByComparingTo("15");
    }

    @Test
    void draftCanBeUpdatedAndConfirmedDocumentsAreLocked() throws Exception {
        String stockInId = createStockIn(new BigDecimal("10"));

        mvc.perform(put("/api/v1/inventory/stock-ins/" + stockInId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "remark", "改后",
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", new BigDecimal("12"),
                                        "unitPrice", new BigDecimal("90")))))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode detail = getJson("/api/v1/inventory/stock-ins/" + stockInId);
        assertThat(detail.path("data").path("totalQuantity").decimalValue()).isEqualByComparingTo("12");
        assertThat(detail.path("data").path("remark").asText()).isEqualTo("改后");
        assertThat(stockQuantity()).isEqualByComparingTo("0");

        confirm("/api/v1/inventory/stock-ins", stockInId);

        mvc.perform(put("/api/v1/inventory/stock-ins/" + stockInId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", new BigDecimal("1")))))))
                .andExpect(jsonPath("$.code").value("A0409"));

        JsonNode page = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        assertThat(page.path("data").path("total").asInt()).isEqualTo(1);
        JsonNode stock = page.path("data").path("records").get(0);
        assertThat(stock.path("productName").asText()).startsWith("库存测试品_");
        assertThat(stock.path("warehouseName").asText()).isEqualTo("库存测试仓");
        assertThat(stock.path("quantity").decimalValue()).isEqualByComparingTo("12");
    }

    @Test
    void blocksDeletingProductOrWarehouseWithStock() throws Exception {
        String stockInId = createStockIn(new BigDecimal("3"));
        confirm("/api/v1/inventory/stock-ins", stockInId);

        mvc.perform(delete("/api/v1/inventory/products/" + productId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(delete("/api/v1/inventory/warehouses/" + warehouseId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0409"));

        assertThat(stockQuantity()).isEqualByComparingTo("3");
    }

    private String createStockIn(BigDecimal quantity) throws Exception {
        String response = mvc.perform(post("/api/v1/inventory/stock-ins")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", quantity))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode root = objectMapper.readTree(response);
        String id = root.path("data").asText();
        JsonNode detail = getJson("/api/v1/inventory/stock-ins/" + id);
        assertThat(detail.path("data").path("code").asText()).startsWith("RK");
        assertThat(detail.path("data").path("status").asText()).isEqualTo("DRAFT");
        return id;
    }

    private String createStockOut(BigDecimal quantity) throws Exception {
        String response = mvc.perform(post("/api/v1/inventory/stock-outs")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "warehouseId", warehouseId,
                                "items", List.of(Map.of(
                                        "productId", productId,
                                        "quantity", quantity))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = objectMapper.readTree(response).path("data").asText();
        JsonNode detail = getJson("/api/v1/inventory/stock-outs/" + id);
        assertThat(detail.path("data").path("code").asText()).startsWith("CK");
        return id;
    }

    @Test
    void validatesProductStorageAgainstLocationAttributes() throws Exception {
        String coldProduct = postForId("/api/v1/inventory/products", Map.of(
                "name", "冷藏品_" + suffix(),
                "unit", "箱",
                "purchasePrice", new BigDecimal("10"),
                "storageZone", "COLD",
                "status", 1));
        String normalLocation = postForId("/api/v1/inventory/locations", Map.of(
                "warehouseId", warehouseId,
                "code", "NORM_" + suffix(),
                "name", "常温库位",
                "temperatureZone", "NORMAL",
                "status", 1));
        String coldLocation = postForId("/api/v1/inventory/locations", Map.of(
                "warehouseId", warehouseId,
                "code", "COLD_" + suffix(),
                "name", "冷藏库位",
                "temperatureZone", "COLD",
                "status", 1));

        String wrong = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "locationId", normalLocation,
                "items", List.of(Map.of(
                        "productId", coldProduct,
                        "quantity", new BigDecimal("1")))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + wrong + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        String right = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "locationId", coldLocation,
                "items", List.of(Map.of(
                        "productId", coldProduct,
                        "quantity", new BigDecimal("1")))));
        confirm("/api/v1/inventory/stock-ins", right);

        String hazardProduct = postForId("/api/v1/inventory/products", Map.of(
                "name", "危化品_" + suffix(),
                "unit", "桶",
                "purchasePrice", new BigDecimal("20"),
                "hazardFlag", 1,
                "status", 1));
        String hazardStockIn = postForId("/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "locationId", coldLocation,
                "items", List.of(Map.of(
                        "productId", hazardProduct,
                        "quantity", new BigDecimal("1")))));
        mvc.perform(post("/api/v1/inventory/stock-ins/" + hazardStockIn + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private void confirm(String base, String id) throws Exception {
        mvc.perform(post(base + "/" + id + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private BigDecimal locationQuantity(String locationId) throws Exception {
        JsonNode rows = getJson("/api/v1/inventory/location-stock",
                "warehouseId", warehouseId, "locationId", locationId).path("data");
        return rows.isEmpty() ? BigDecimal.ZERO
                : rows.get(0).path("quantity").decimalValue();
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

    private JsonNode getJsonWithCompany(String url, String companyId, String... params)
            throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token)
                .header("X-Company-Id", companyId);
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
