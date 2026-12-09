package com.huagong.erp.platform.dataimport;

import com.alibaba.excel.EasyExcel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.dataimport.dto.OpeningPayableImportRow;
import com.huagong.erp.platform.dataimport.dto.OpeningReceivableImportRow;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OpeningBusinessImportTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;


    private String token;
    private String customerName;
    private String supplierName;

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
        customerName = "期初客户_" + suffix();
        supplierName = "期初供应商_" + suffix();
        postForId("/api/v1/crm/customers", Map.of(
                "name", customerName, "type", "COMPANY", "status", 1));
        postForId("/api/v1/purchase/suppliers", Map.of(
                "name", supplierName, "status", 1));
    }

    @Test
    void importsOpeningReceivablesAndReceivesPayment() throws Exception {
        OpeningReceivableImportRow first = new OpeningReceivableImportRow();
        first.setCustomerName(customerName);
        first.setSourceNo("OPEN-AR-1");
        first.setAmount("100");
        first.setReceivedAmount("30");
        first.setDueDate(LocalDate.now().plusDays(10).toString());
        OpeningReceivableImportRow second = new OpeningReceivableImportRow();
        second.setCustomerName(customerName);
        second.setSourceNo("OPEN-AR-2");
        second.setAmount("200");
        second.setReceivedAmount("200");

        JsonNode result = importFile("opening-receivables",
                excel(OpeningReceivableImportRow.class, List.of(first, second)));
        assertThat(result.path("data").path("success").asInt()).isEqualTo(2);

        JsonNode page = getJson("/api/v1/finance/receivables",
                "keyword", customerName, "size", "50").path("data");
        assertThat(page.path("total").asInt()).isEqualTo(2);
        JsonNode partial = findByCode(page, "OPEN-AR-1");
        assertThat(partial.path("receivedAmount").decimalValue()).isEqualByComparingTo("30");
        assertThat(partial.path("outstandingAmount").decimalValue()).isEqualByComparingTo("70");
        assertThat(partial.path("status").asText()).isEqualTo("PARTIAL");
        JsonNode paid = findByCode(page, "OPEN-AR-2");
        assertThat(paid.path("status").asText()).isEqualTo("PAID");

        mvc.perform(post("/api/v1/finance/receivables/" + partial.path("id").asText() + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("70")))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode after = findByCode(getJson("/api/v1/finance/receivables",
                "keyword", customerName, "size", "50").path("data"), "OPEN-AR-1");
        assertThat(after.path("status").asText()).isEqualTo("PAID");
        assertThat(after.path("outstandingAmount").decimalValue()).isEqualByComparingTo("0");

        OpeningReceivableImportRow invalid = new OpeningReceivableImportRow();
        invalid.setCustomerName("不存在的客户_" + suffix());
        invalid.setAmount("10");
        JsonNode failed = importFile("opening-receivables",
                excel(OpeningReceivableImportRow.class, List.of(invalid)));
        assertThat(failed.path("data").path("success").asInt()).isZero();
        assertThat(failed.path("data").path("errors").get(0).path("message").asText())
                .contains("客户名称不存在");
    }

    @Test
    void openingReceivablesSkipOrUpdateBySourceNo() throws Exception {
        OpeningReceivableImportRow row = new OpeningReceivableImportRow();
        row.setCustomerName(customerName);
        row.setSourceNo("OPEN-AR-DUP");
        row.setAmount("100");
        row.setReceivedAmount("10");
        row.setDueDate(LocalDate.now().plusDays(5).toString());
        byte[] content = excel(OpeningReceivableImportRow.class, List.of(row));

        assertThat(importFile("opening-receivables", content).path("data").path("success").asInt())
                .isEqualTo(1);
        JsonNode skip = importFile("opening-receivables", content);
        assertThat(skip.path("data").path("success").asInt()).isZero();
        assertThat(skip.path("data").path("skipped").asInt()).isEqualTo(1);

        row.setAmount("120");
        content = excel(OpeningReceivableImportRow.class, List.of(row));
        JsonNode update = importFile("opening-receivables", content, "UPDATE");
        assertThat(update.path("data").path("success").asInt()).isEqualTo(1);
        JsonNode page = getJson("/api/v1/finance/receivables",
                "keyword", customerName, "size", "50").path("data");
        assertThat(page.path("records").get(0).path("amount").decimalValue())
                .isEqualByComparingTo("120");
    }

    @Test
    void openingPayablesSkipOrUpdateBySourceNo() throws Exception {
        OpeningPayableImportRow row = new OpeningPayableImportRow();
        row.setSupplierName(supplierName);
        row.setSourceNo("OPEN-AP-DUP");
        row.setAmount("200");
        row.setPaidAmount("0");
        row.setDueDate(LocalDate.now().plusDays(5).toString());
        byte[] content = excel(OpeningPayableImportRow.class, List.of(row));

        assertThat(importFile("opening-payables", content).path("data").path("success").asInt())
                .isEqualTo(1);
        JsonNode skip = importFile("opening-payables", content);
        assertThat(skip.path("data").path("skipped").asInt()).isEqualTo(1);

        row.setAmount("260");
        content = excel(OpeningPayableImportRow.class, List.of(row));
        JsonNode update = importFile("opening-payables", content, "UPDATE");
        assertThat(update.path("data").path("success").asInt()).isEqualTo(1);
        JsonNode page = getJson("/api/v1/finance/payables",
                "keyword", "OPEN-AP-DUP", "size", "50").path("data");
        assertThat(page.path("records").get(0).path("totalAmount").decimalValue())
                .isEqualByComparingTo("260");
    }

    @Test
    void importsOpeningPayablesAndPays() throws Exception {
        OpeningPayableImportRow row = new OpeningPayableImportRow();
        row.setSupplierName(supplierName);
        row.setSourceNo("OPEN-AP-1");
        row.setAmount("300");
        row.setPaidAmount("100");
        row.setDueDate(LocalDate.now().plusDays(20).toString());

        JsonNode result = importFile("opening-payables",
                excel(OpeningPayableImportRow.class, List.of(row)));
        assertThat(result.path("data").path("success").asInt()).isEqualTo(1);

        JsonNode page = getJson("/api/v1/finance/payables",
                "keyword", "OPEN-AP-1", "size", "50").path("data");
        assertThat(page.path("total").asInt()).isEqualTo(1);
        JsonNode payable = page.path("records").get(0);
        assertThat(payable.path("outstandingAmount").decimalValue()).isEqualByComparingTo("200");
        assertThat(payable.path("status").asText()).isEqualTo("PARTIAL");

        mvc.perform(post("/api/v1/finance/payables/" + payable.path("id").asText() + "/payments")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("200")))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode paid = getJson("/api/v1/finance/payables",
                "keyword", "OPEN-AP-1", "size", "50").path("data").path("records").get(0);
        assertThat(paid.path("status").asText()).isEqualTo("PAID");
        assertThat(paid.path("outstandingAmount").decimalValue()).isEqualByComparingTo("0");
    }

    private JsonNode findByCode(JsonNode page, String code) {
        for (JsonNode record : page.path("records")) {
            if (code.equals(record.path("contractCode").asText())) {
                return record;
            }
        }
        throw new AssertionError("not found: " + code);
    }

    private JsonNode importFile(String type, byte[] content) throws Exception {
        return importFile(type, content, "SKIP");
    }

    private JsonNode importFile(String type, byte[] content, String onDuplicate) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", type + ".xlsx", XLSX, content);
        String response = mvc.perform(multipart("/api/v1/import/" + type + "?onDuplicate=" + onDuplicate)
                        .file(file)
                        .header(AUTH, "Bearer " + token))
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
