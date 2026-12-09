package com.huagong.erp.platform.dataimport;

import com.alibaba.excel.EasyExcel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.dataimport.dto.CustomerImportRow;
import com.huagong.erp.platform.dataimport.dto.OpeningStockImportRow;
import com.huagong.erp.platform.dataimport.dto.ProductImportRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DataImportTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    }

    @Test
    void importsCustomersAndReportsRowErrors() throws Exception {
        String prefix = "导入客户_" + suffix();
        CustomerImportRow first = new CustomerImportRow();
        first.setName(prefix + "_A");
        first.setType("单位");
        first.setPhone("13800001111");
        first.setEmail("a@example.com");
        CustomerImportRow second = new CustomerImportRow();
        second.setName(prefix + "_B");
        second.setType("个人");

        JsonNode result = importFile("customers", excel(CustomerImportRow.class, List.of(first, second)));
        assertThat(result.path("data").path("total").asInt()).isEqualTo(2);
        assertThat(result.path("data").path("success").asInt()).isEqualTo(2);
        assertThat(result.path("data").path("errors").size()).isZero();
        assertThat(customerPage(prefix).path("data").path("total").asInt()).isEqualTo(2);

        CustomerImportRow invalid = new CustomerImportRow();
        invalid.setName("");
        invalid.setEmail("bad-email");
        JsonNode failed = importFile("customers", excel(CustomerImportRow.class, List.of(invalid)));
        assertThat(failed.path("data").path("success").asInt()).isZero();
        assertThat(failed.path("data").path("errors").size()).isGreaterThanOrEqualTo(2);
        assertThat(customerPage(prefix).path("data").path("total").asInt()).isEqualTo(2);
    }

    @Test
    void importsProductsAndValidatesNumbers() throws Exception {
        String prefix = "导入产品_" + suffix();
        ProductImportRow invalid = new ProductImportRow();
        invalid.setName(prefix + "_X");
        invalid.setPurchasePrice("abc");

        JsonNode failed = importFile("products", excel(ProductImportRow.class, List.of(invalid)));
        assertThat(failed.path("data").path("success").asInt()).isZero();
        assertThat(failed.path("data").path("errors").get(0).path("message").asText())
                .contains("采购价格式不正确");
        assertThat(productPage(prefix).path("data").path("total").asInt()).isZero();

        ProductImportRow valid = new ProductImportRow();
        valid.setName(prefix + "_Y");
        valid.setUnit("袋");
        valid.setPurchasePrice("10.5");
        valid.setSalePrice("15");
        valid.setSafetyStock("5");
        JsonNode result = importFile("products", excel(ProductImportRow.class, List.of(valid)));
        assertThat(result.path("data").path("success").asInt()).isEqualTo(1);
        JsonNode page = productPage(prefix).path("data");
        assertThat(page.path("total").asInt()).isEqualTo(1);
        assertThat(page.path("records").get(0).path("purchasePrice").decimalValue())
                .isEqualByComparingTo("10.5");
        assertThat(page.path("records").get(0).path("code").asText()).startsWith("CP");
    }

    @Test
    void importsOpeningStockWithBatches() throws Exception {
        String warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "OS_" + suffix(), "name", "期初仓_" + suffix(), "status", 1));
        String productName = "期初产品_" + suffix();
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", productName, "unit", "袋", "purchasePrice", new BigDecimal("8"), "status", 1));
        JsonNode product = page("/api/v1/inventory/products", productName)
                .path("data").path("records").get(0);
        String productCode = product.path("code").asText();
        String warehouseCode = getJson("/api/v1/inventory/warehouses?current=1&size=10&keyword=OS_")
                .path("data").path("records").get(0).path("code").asText();

        OpeningStockImportRow first = new OpeningStockImportRow();
        first.setWarehouseCode(warehouseCode);
        first.setProductCode(productCode);
        first.setQuantity("6");
        first.setBatchNo("OS-B1");
        first.setExpiryDate(LocalDate.now().plusDays(30).toString());
        OpeningStockImportRow second = new OpeningStockImportRow();
        second.setWarehouseCode(warehouseCode);
        second.setProductCode(productCode);
        second.setQuantity("4");
        second.setBatchNo("OS-B2");

        JsonNode result = importFile("opening-stocks", excel(OpeningStockImportRow.class, List.of(first, second)));
        assertThat(result.path("data").path("success").asInt()).isEqualTo(2);

        JsonNode stock = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        assertThat(stock.path("data").path("total").asInt()).isEqualTo(1);
        assertThat(stock.path("data").path("records").get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("10");
        JsonNode batches = getJson("/api/v1/inventory/batches",
                "productId", productId, "warehouseId", warehouseId);
        assertThat(batches.path("data").path("total").asInt()).isEqualTo(2);

        OpeningStockImportRow invalid = new OpeningStockImportRow();
        invalid.setWarehouseCode(warehouseCode);
        invalid.setProductCode("NOT-EXIST");
        invalid.setQuantity("5");
        JsonNode failed = importFile("opening-stocks", excel(OpeningStockImportRow.class, List.of(invalid)));
        assertThat(failed.path("data").path("success").asInt()).isZero();
        assertThat(failed.path("data").path("errors").get(0).path("message").asText())
                .contains("产品编号不存在");

        JsonNode unchanged = getJson("/api/v1/inventory/stocks",
                "productId", productId, "warehouseId", warehouseId);
        assertThat(unchanged.path("data").path("records").get(0).path("quantity").decimalValue())
                .isEqualByComparingTo("10");
    }

    @Test
    void downloadsImportTemplates() throws Exception {
        mvc.perform(get("/api/v1/import/templates/customers")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")));

        mvc.perform(get("/api/v1/import/templates/products")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")));

        mvc.perform(get("/api/v1/import/templates/opening-stocks")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")));
    }

    @Test
    void deduplicatesCustomersByCodeWithSkipOrUpdate() throws Exception {
        String prefix = "查重客户_" + suffix();
        String code = "IMP-" + suffix();
        CustomerImportRow first = new CustomerImportRow();
        first.setCode(code);
        first.setName(prefix + "_A");
        first.setType("单位");

        JsonNode created = importFile("customers", excel(CustomerImportRow.class, List.of(first)));
        assertThat(created.path("data").path("success").asInt()).isEqualTo(1);
        assertThat(created.path("data").path("skipped").asInt()).isZero();

        CustomerImportRow second = new CustomerImportRow();
        second.setCode(code);
        second.setName(prefix + "_B");
        JsonNode skipped = importFile("customers", excel(CustomerImportRow.class, List.of(second)), "SKIP");
        assertThat(skipped.path("data").path("success").asInt()).isZero();
        assertThat(skipped.path("data").path("skipped").asInt()).isEqualTo(1);
        assertThat(customerPage(prefix).path("data").path("records").get(0).path("name").asText())
                .isEqualTo(prefix + "_A");

        JsonNode updated = importFile("customers", excel(CustomerImportRow.class, List.of(second)), "UPDATE");
        assertThat(updated.path("data").path("success").asInt()).isEqualTo(1);
        assertThat(customerPage(prefix).path("data").path("records").get(0).path("name").asText())
                .isEqualTo(prefix + "_B");
    }

    private JsonNode importFile(String type, byte[] content) throws Exception {
        return importFile(type, content, null);
    }

    private JsonNode importFile(String type, byte[] content, String onDuplicate) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", type + ".xlsx", XLSX, content);
        var request = multipart("/api/v1/import/" + type)
                .file(file)
                .header(AUTH, "Bearer " + token);
        if (onDuplicate != null) {
            request = request.param("onDuplicate", onDuplicate);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private JsonNode customerPage(String keyword) throws Exception {
        return page("/api/v1/crm/customers", keyword);
    }

    private JsonNode productPage(String keyword) throws Exception {
        return page("/api/v1/inventory/products", keyword);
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

    private JsonNode page(String url, String keyword) throws Exception {
        String response = mvc.perform(get(url)
                        .header(AUTH, "Bearer " + token)
                        .param("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private byte[] excel(Class<?> head, List<?> rows) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        EasyExcel.write(output, head).sheet("data").doWrite(rows);
        return output.toByteArray();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
