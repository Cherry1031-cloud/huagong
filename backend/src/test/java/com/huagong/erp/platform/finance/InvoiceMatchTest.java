package com.huagong.erp.platform.finance;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.finance.invoice.entity.FinInvoice;
import com.huagong.erp.platform.finance.invoice.mapper.FinInvoiceMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalReceiptRecord;
import com.huagong.erp.platform.sales.payment.mapper.SalReceiptRecordMapper;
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
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InvoiceMatchTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FinInvoiceMapper invoiceMapper;

    @Autowired
    private SalContractMapper contractMapper;

    @Autowired
    private SalReceiptRecordMapper receiptMapper;

    private String token;
    private Long contractId;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();

        SalContract contract = new SalContract();
        contract.setCode("MATCH-" + System.nanoTime());
        contract.setCustomerId(0L);
        contract.setTitle("核销合同");
        contract.setStatus("ACTIVE");
        contract.setCurrency("CNY");
        contract.setExchangeRate(BigDecimal.ONE);
        contract.setTotalAmount(new BigDecimal("1060"));
        contract.setBaseTotalAmount(new BigDecimal("1060"));
        contractMapper.insert(contract);
        contractId = contract.getId();

        receipt(500);
        receipt(600);
    }

    @Test
    void autoMatchesReceiptsAndCanBeCleared() throws Exception {
        Long invoiceId = invoice(contractId);

        JsonNode matched = postForData("/api/v1/finance/invoices/" + invoiceId + "/matching/auto");
        assertThat(matched.path("invoiceAmount").decimalValue()).isEqualByComparingTo("1060");
        assertThat(matched.path("matchedAmount").decimalValue()).isEqualByComparingTo("1060");
        assertThat(matched.path("remainingAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(matched.path("allocations").size()).isEqualTo(2);

        JsonNode again = postForData("/api/v1/finance/invoices/" + invoiceId + "/matching/auto");
        assertThat(again.path("matchedAmount").decimalValue()).isEqualByComparingTo("1060");
        assertThat(again.path("allocations").size()).isEqualTo(2);

        mvc.perform(delete("/api/v1/finance/invoices/" + invoiceId + "/matching")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode cleared = getForData("/api/v1/finance/invoices/" + invoiceId + "/matching");
        assertThat(cleared.path("matchedAmount").decimalValue()).isEqualByComparingTo("0");
        assertThat(cleared.path("remainingAmount").decimalValue()).isEqualByComparingTo("1060");
    }

    @Test
    void manuallyAllocatesAReceiptToInvoice() throws Exception {
        Long invoiceId = invoice(contractId);
        JsonNode options = getForData("/api/v1/finance/invoices/" + invoiceId + "/matching/receipts");
        assertThat(options.size()).isEqualTo(2);
        String receiptId = options.get(0).path("receiptId").asText();
        assertThat(options.get(0).path("availableAmount").decimalValue())
                .isEqualByComparingTo("500");

        String response = mvc.perform(post("/api/v1/finance/invoices/" + invoiceId + "/matching")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "receiptId", receiptId,
                                "amount", new BigDecimal("300")))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        JsonNode matched = objectMapper.readTree(response).path("data");
        assertThat(matched.path("matchedAmount").decimalValue()).isEqualByComparingTo("300");
        assertThat(matched.path("remainingAmount").decimalValue()).isEqualByComparingTo("760");

        mvc.perform(post("/api/v1/finance/invoices/" + invoiceId + "/matching")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "receiptId", receiptId,
                                "amount", new BigDecimal("300")))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    @Test
    void rejectsInvoiceWithoutContract() throws Exception {
        Long invoiceId = invoice(null);
        mvc.perform(post("/api/v1/finance/invoices/" + invoiceId + "/matching/auto")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private Long invoice(Long contract) {
        FinInvoice invoice = new FinInvoice();
        invoice.setDirection("SALES");
        invoice.setInvoiceType("SPECIAL");
        invoice.setInvoiceNo("MATCH-INV-" + System.nanoTime());
        invoice.setPartnerId(0L);
        invoice.setPartnerName("测试客户");
        invoice.setInvoiceDate(LocalDate.now());
        invoice.setTotalAmount(new BigDecimal("1060"));
        invoice.setBaseTotalAmount(new BigDecimal("1060"));
        invoice.setTaxRate(BigDecimal.ZERO);
        invoice.setStatus("NORMAL");
        invoice.setContractId(contract);
        invoiceMapper.insert(invoice);
        return invoice.getId();
    }

    private void receipt(long amount) {
        SalReceiptRecord receipt = new SalReceiptRecord();
        receipt.setPlanId(0L);
        receipt.setCustomerId(0L);
        receipt.setContractId(contractId);
        receipt.setAmount(new BigDecimal(amount));
        receipt.setReceiveDate(LocalDate.now());
        receiptMapper.insert(receipt);
    }

    private JsonNode postForData(String url) throws Exception {
        String response = mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private JsonNode getForData(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }
}
