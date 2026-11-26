package com.huagong.erp.platform.dataimport;

import com.alibaba.excel.EasyExcel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.dataimport.dto.CustomerImportRow;
import com.huagong.erp.platform.dataimport.dto.ProductImportRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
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
    void downloadsImportTemplates() throws Exception {
        mvc.perform(get("/api/v1/import/templates/customers")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")));

        mvc.perform(get("/api/v1/import/templates/products")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")));
    }

    private JsonNode importFile(String type, byte[] content) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", type + ".xlsx", XLSX, content);
        String response = mvc.perform(multipart("/api/v1/import/" + type)
                        .file(file)
                        .header(AUTH, "Bearer " + token))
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
