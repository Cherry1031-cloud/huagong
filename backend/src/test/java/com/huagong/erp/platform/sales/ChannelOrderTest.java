package com.huagong.erp.platform.sales;

import com.alibaba.excel.EasyExcel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.sales.channel.dto.ChannelOrderImportRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChannelOrderTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerName;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
        customerName = "渠道客户_" + suffix();
        mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", customerName, "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void importsGroupsAndConvertsToContract() throws Exception {
        String externalNo = "TB-" + suffix();
        MockMultipartFile file = excel(List.of(
                row(externalNo, "TAOBAO", customerName, "2027-10-10", "Product A", "2", "100"),
                row(externalNo, "TAOBAO", customerName, "2027-10-10", "Product B", "1", "50")));
        mvc.perform(multipart("/api/v1/sales/channel-orders/import")
                        .file(file)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.success").value(1));

        JsonNode page = getJson("/api/v1/sales/channel-orders", "keyword", externalNo).path("data");
        JsonNode order = page.path("records").get(0);
        String orderId = order.path("id").asText();
        assertThat(order.path("totalAmount").decimalValue()).isEqualByComparingTo("250");
        assertThat(order.path("status").asText()).isEqualTo("IMPORTED");

        String contractId = postForId("/api/v1/sales/channel-orders/" + orderId + "/convert");
        JsonNode converted = getJson("/api/v1/sales/channel-orders/" + orderId).path("data");
        assertThat(converted.path("status").asText()).isEqualTo("CONVERTED");
        assertThat(converted.path("contractId").asText()).isEqualTo(contractId);
        assertThat(converted.path("items").size()).isEqualTo(2);

        JsonNode contract = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(contract.path("totalAmount").decimalValue()).isEqualByComparingTo("250");
        assertThat(contract.path("items").size()).isEqualTo(2);
        assertThat(contract.path("customerName").asText()).isEqualTo(customerName);

        mvc.perform(delete("/api/v1/sales/channel-orders/" + orderId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void duplicateOrderAndUnknownCustomerAreRejected() throws Exception {
        String externalNo = "JD-" + suffix();
        MockMultipartFile file = excel(List.of(
                row(externalNo, "JD", customerName, "2027-10-11", "Product A", "1", "80")));
        mvc.perform(multipart("/api/v1/sales/channel-orders/import")
                        .file(file).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.success").value(1));

        mvc.perform(multipart("/api/v1/sales/channel-orders/import")
                        .file(file).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.success").value(0))
                .andExpect(jsonPath("$.data.errors[0].message").value(org.hamcrest.Matchers.containsString("已存在")));

        MockMultipartFile unknown = excel(List.of(
                row("UNK-" + suffix(), "OTHER", "不存在客户" + suffix(),
                        "2027-10-11", "Product A", "1", "80")));
        mvc.perform(multipart("/api/v1/sales/channel-orders/import")
                        .file(unknown).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.data.success").value(0))
                .andExpect(jsonPath("$.data.errors[0].message").value(org.hamcrest.Matchers.containsString("客户不存在")));
    }

    private MockMultipartFile excel(List<ChannelOrderImportRow> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, ChannelOrderImportRow.class).sheet("渠道订单").doWrite(rows);
        return new MockMultipartFile("file", "channel.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
    }

    private ChannelOrderImportRow row(String externalNo, String channel, String customer, String date,
                                      String product, String quantity, String price) {
        ChannelOrderImportRow row = new ChannelOrderImportRow();
        row.setExternalNo(externalNo);
        row.setChannel(channel);
        row.setCustomerName(customer);
        row.setOrderDate(date);
        row.setProductName(product);
        row.setQuantity(new BigDecimal(quantity));
        row.setUnitPrice(new BigDecimal(price));
        return row;
    }

    private String postForId(String url) throws Exception {
        String response = mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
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
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
