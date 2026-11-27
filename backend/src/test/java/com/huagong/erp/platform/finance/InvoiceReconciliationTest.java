package com.huagong.erp.platform.finance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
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
import java.time.LocalDate;
import java.util.HashMap;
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
class InvoiceReconciliationTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SalContractMapper contractMapper;

    @Autowired
    private SalPaymentPlanMapper paymentPlanMapper;

    private String token;
    private String customerName;
    private String customerId;
    private SalContract contract;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();

        customerName = "对账客户_" + suffix();
        customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", customerName, "status", 1));

        contract = new SalContract();
        contract.setCode("HT-" + suffix());
        contract.setCustomerId(Long.valueOf(customerId));
        contract.setTitle("对账合同");
        contract.setStatus("ACTIVE");
        contract.setCurrency("CNY");
        contract.setExchangeRate(BigDecimal.ONE);
        contract.setTaxRate(new BigDecimal("0.06"));
        contract.setAmountExclTax(new BigDecimal("1000"));
        contract.setTaxAmount(new BigDecimal("60"));
        contract.setAmountInclTax(new BigDecimal("1060"));
        contract.setTotalAmount(new BigDecimal("1060"));
        contract.setBaseTotalAmount(new BigDecimal("1060"));
        contractMapper.insert(contract);

        SalPaymentPlan plan = new SalPaymentPlan();
        plan.setContractId(contract.getId());
        plan.setCustomerId(Long.valueOf(customerId));
        plan.setSeq(1);
        plan.setPlanDate(LocalDate.now().plusDays(30));
        plan.setAmount(new BigDecimal("1060"));
        plan.setReceivedAmount(new BigDecimal("424"));
        plan.setStatus("PARTIAL");
        paymentPlanMapper.insert(plan);
    }

    @Test
    void reconcilesInvoicesAndPreventsOverInvoicing() throws Exception {
        String firstInvoice = postForId("/api/v1/finance/invoices", invoiceBody("600", true));

        mvc.perform(post("/api/v1/finance/invoices")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invoiceBody("500", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0409"));

        String secondInvoice = postForId("/api/v1/finance/invoices", invoiceBody("460", true));

        JsonNode data = reconciliation();
        JsonNode row = data.path("rows").get(0);
        assertThat(data.path("rows").size()).isEqualTo(1);
        assertThat(row.path("contractCode").asText()).isEqualTo(contract.getCode());
        assertThat(row.path("contractAmount").decimalValue()).isEqualByComparingTo("1060");
        assertThat(row.path("invoicedAmount").decimalValue()).isEqualByComparingTo("1060");
        assertThat(row.path("uninvoicedAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(row.path("receivedAmount").decimalValue()).isEqualByComparingTo("424");
        assertThat(row.path("outstandingAmount").decimalValue()).isEqualByComparingTo("636");
        assertThat(row.path("invoiceOutstandingAmount").decimalValue()).isEqualByComparingTo("636");
        assertThat(row.path("invoiceCount").asInt()).isEqualTo(2);
        assertThat(row.path("status").asText()).isEqualTo("INVOICED");

        postForId("/api/v1/finance/invoices", invoiceBody("106", false));
        JsonNode summary = reconciliation().path("summary");
        assertThat(summary.path("unlinkedInvoiceCount").asInt()).isEqualTo(1);
        assertThat(summary.path("unlinkedInvoiceAmount").decimalValue()).isEqualByComparingTo("106");

        mvc.perform(post("/api/v1/finance/invoices/" + secondInvoice + "/void")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode afterVoid = reconciliation().path("rows").get(0);
        assertThat(afterVoid.path("invoicedAmount").decimalValue()).isEqualByComparingTo("600");
        assertThat(afterVoid.path("uninvoicedAmount").decimalValue()).isEqualByComparingTo("460");
        assertThat(afterVoid.path("invoiceOutstandingAmount").decimalValue()).isEqualByComparingTo("176");
        assertThat(afterVoid.path("status").asText()).isEqualTo("PARTIAL");
        assertThat(firstInvoice).isNotBlank();
    }

    @Test
    void filtersByDateAndExportsExcel() throws Exception {
        postForId("/api/v1/finance/invoices", invoiceBody("1060", true));

        JsonNode inPeriod = reconciliation("2026-11-01", "2026-11-30").path("rows").get(0);
        assertThat(inPeriod.path("invoicedAmount").decimalValue()).isEqualByComparingTo("1060");
        assertThat(inPeriod.path("receivedAmount").decimalValue()).isEqualByComparingTo("0");

        JsonNode outOfPeriod = reconciliation("2025-01-01", "2025-12-31").path("rows").get(0);
        assertThat(outOfPeriod.path("invoicedAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(outOfPeriod.path("status").asText()).isEqualTo("UNINVOICED");

        byte[] excel = mvc.perform(get("/api/v1/finance/invoices/reconciliation/export")
                        .header(AUTH, "Bearer " + token)
                        .param("keyword", customerName))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(excel.length).isGreaterThan(100);
    }

    private JsonNode reconciliation(String from, String to) throws Exception {
        String response = mvc.perform(get("/api/v1/finance/invoices/reconciliation")
                        .header(AUTH, "Bearer " + token)
                        .param("keyword", customerName)
                        .param("from", from)
                        .param("to", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private JsonNode reconciliation() throws Exception {
        String response = mvc.perform(get("/api/v1/finance/invoices/reconciliation")
                        .header(AUTH, "Bearer " + token)
                        .param("keyword", customerName))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private Map<String, Object> invoiceBody(String amount, boolean linkContract) {
        Map<String, Object> body = new HashMap<>();
        body.put("direction", "SALES");
        body.put("invoiceType", "SPECIAL");
        body.put("invoiceNo", "RINV-" + suffix());
        body.put("partnerId", customerId);
        body.put("invoiceDate", "2026-11-27");
        body.put("totalAmount", new BigDecimal(amount));
        body.put("taxRate", new BigDecimal("0.06"));
        if (linkContract) {
            body.put("contractId", String.valueOf(contract.getId()));
        }
        return body;
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
