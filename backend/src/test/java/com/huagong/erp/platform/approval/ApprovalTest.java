package com.huagong.erp.platform.approval;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.approval.entity.SysApprovalFlow;
import com.huagong.erp.platform.approval.entity.SysApprovalFlowStep;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowStepMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.approval.enabled=true")
@AutoConfigureMockMvc
@Transactional
class ApprovalTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysApprovalFlowMapper flowMapper;

    @Autowired
    private SysApprovalFlowStepMapper flowStepMapper;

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
        flowMapper.delete(Wrappers.<SysApprovalFlow>lambdaQuery());
        flowStepMapper.delete(Wrappers.<SysApprovalFlowStep>lambdaQuery());
    }

    @Test
    void purchaseOrderRequiresTwoStepApproval() throws Exception {
        createFlow("PURCHASE_ORDER", List.of("R_ADMIN", "R_PURCHASE"));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "审批产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("10"), "status", 1));
        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "审批供应商_" + suffix(), "status", 1));
        String orderId = createOrder(supplierId, productId);

        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode order = getJson("/api/v1/purchase/orders/" + orderId).path("data");
        String orderCode = order.path("code").asText();
        assertThat(order.path("status").asText()).isEqualTo("PENDING_APPROVAL");

        JsonNode instance = approvalByKeyword(orderCode);
        String instanceId = instance.path("id").asText();
        assertThat(instance.path("totalSteps").asInt()).isEqualTo(2);
        assertThat(instance.path("canApprove").asBoolean()).isTrue();

        approve(instanceId, "一级通过");
        assertThat(getJson("/api/v1/purchase/orders/" + orderId).path("data").path("status").asText())
                .isEqualTo("PENDING_APPROVAL");
        JsonNode step2 = getJson("/api/v1/approvals/" + instanceId).path("data");
        assertThat(step2.path("currentStep").asInt()).isEqualTo(2);

        approve(instanceId, "二级通过");
        assertThat(getJson("/api/v1/purchase/orders/" + orderId).path("data").path("status").asText())
                .isEqualTo("CONFIRMED");

        String rejectedOrderId = createOrder(supplierId, productId);
        mvc.perform(post("/api/v1/purchase/orders/" + rejectedOrderId + "/confirm")
                        .header(AUTH, "Bearer " + token));
        String rejectedCode = getJson("/api/v1/purchase/orders/" + rejectedOrderId)
                .path("data").path("code").asText();
        String rejectedInstance = approvalByKeyword(rejectedCode).path("id").asText();
        mvc.perform(post("/api/v1/approvals/" + rejectedInstance + "/reject")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "预算不足"))))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/purchase/orders/" + rejectedOrderId)
                .path("data").path("status").asText()).isEqualTo("DRAFT");
    }

    @Test
    void stepConditionsRouteByAmount() throws Exception {
        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "PURCHASE_ORDER",
                                "name", "条件流程_" + suffix(),
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", List.of(
                                        Map.of("roleCode", "R_ADMIN",
                                                "conditionOperator", "LT",
                                                "conditionAmount", new BigDecimal("100")),
                                        Map.of("roleCode", "R_PURCHASE",
                                                "conditionOperator", "GTE",
                                                "conditionAmount", new BigDecimal("100")))))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode flowView = getJson("/api/v1/approval-flows", "current", "1", "size", "10")
                .path("data").path("records").get(0);
        assertThat(flowView.path("steps").get(0).path("conditionOperator").asText())
                .isEqualTo("LT");
        assertThat(flowView.path("steps").get(1).path("conditionOperator").asText())
                .isEqualTo("GTE");

        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "条件供应商_" + suffix(), "status", 1));
        String highProduct = postForId("/api/v1/inventory/products", Map.of(
                "name", "条件高价_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("50"), "status", 1));
        String highOrder = createOrder(supplierId, highProduct);
        mvc.perform(post("/api/v1/purchase/orders/" + highOrder + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String highCode = getJson("/api/v1/purchase/orders/" + highOrder)
                .path("data").path("code").asText();
        JsonNode highInstance = approvalByKeyword(highCode);
        assertThat(highInstance.path("totalSteps").asInt()).isEqualTo(1);
        assertThat(highInstance.path("tasks").get(0).path("stepNo").asInt()).isEqualTo(2);
        approve(highInstance.path("id").asText(), "金额较高");

    }

    @Test
    void batchApprovalDecidesAllSelectedInstances() throws Exception {
        createFlow("PURCHASE_ORDER", List.of("R_ADMIN"));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "批量审批产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("10"), "status", 1));
        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "批量审批供应商_" + suffix(), "status", 1));

        String firstOrder = createOrder(supplierId, productId);
        String secondOrder = createOrder(supplierId, productId);
        mvc.perform(post("/api/v1/purchase/orders/" + firstOrder + "/confirm")
                .header(AUTH, "Bearer " + token)).andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/purchase/orders/" + secondOrder + "/confirm")
                .header(AUTH, "Bearer " + token)).andExpect(jsonPath("$.code").value("0000"));

        String firstCode = getJson("/api/v1/purchase/orders/" + firstOrder).path("data").path("code").asText();
        String secondCode = getJson("/api/v1/purchase/orders/" + secondOrder).path("data").path("code").asText();
        String firstInstance = approvalByKeyword(firstCode).path("id").asText();
        String secondInstance = approvalByKeyword(secondCode).path("id").asText();

        mvc.perform(post("/api/v1/approvals/batch-decide")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(Long.valueOf(firstInstance), Long.valueOf(secondInstance)),
                                "approve", true,
                                "comment", "批量通过"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data").value(2));

        assertThat(getJson("/api/v1/purchase/orders/" + firstOrder).path("data").path("status").asText())
                .isEqualTo("CONFIRMED");
        assertThat(getJson("/api/v1/purchase/orders/" + secondOrder).path("data").path("status").asText())
                .isEqualTo("CONFIRMED");
    }

    @Test
    void payablePaymentWaitsForApproval() throws Exception {
        createFlow("PAYABLE_PAYMENT", List.of("R_ADMIN"));
        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "付款审批供应商_" + suffix(), "status", 1));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "付款审批产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("50"), "status", 1));
        String warehouseId = postForId("/api/v1/inventory/warehouses", Map.of(
                "code", "AP_" + suffix(), "name", "审批仓_" + suffix(), "status", 1));
        String orderId = createOrder(supplierId, productId);
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/receive")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("warehouseId", warehouseId))))
                .andExpect(jsonPath("$.code").value("0000"));
        String orderCode = getJson("/api/v1/purchase/orders/" + orderId)
                .path("data").path("code").asText();
        JsonNode payable = getJson("/api/v1/finance/payables",
                "keyword", orderCode).path("data").path("records").get(0);
        String payableId = payable.path("id").asText();

        JsonNode payment = postJson("/api/v1/finance/payables/" + payableId + "/payments",
                Map.of("amount", new BigDecimal("50")));
        assertThat(payment.path("data").path("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(getJson("/api/v1/finance/payables", "keyword", orderCode)
                .path("data").path("records").get(0).path("paidAmount").decimalValue())
                .isEqualByComparingTo("0");

        mvc.perform(post("/api/v1/finance/payables/" + payableId + "/payments")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("10")))))
                .andExpect(jsonPath("$.code").value("A0409"));

        String instanceId = payment.path("data").path("approvalId").asText();
        approve(instanceId, "同意付款");
        JsonNode after = getJson("/api/v1/finance/payables", "keyword", orderCode)
                .path("data").path("records").get(0);
        assertThat(after.path("paidAmount").decimalValue()).isEqualByComparingTo("50");
        assertThat(after.path("status").asText()).isEqualTo("PARTIAL");
    }


    @Test
    void receivableReceiptWaitsForApproval() throws Exception {
        createFlow("RECEIVABLE_RECEIVE", List.of("R_ADMIN"));
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "收款审批客户_" + suffix(), "type", "COMPANY", "status", 1));
        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "收款审批合同_" + suffix(),
                "type", "PRODUCT",
                "taxRate", 0,
                "items", List.of(Map.of(
                        "productName", "服务A",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "taxRate", 0,
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode plan = getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans")
                .path("data").get(0);
        String planId = plan.path("id").asText();

        JsonNode result = postJson("/api/v1/finance/receivables/" + planId + "/receive",
                Map.of("amount", new BigDecimal("50")));
        assertThat(result.path("data").path("status").asText()).isEqualTo("PENDING_APPROVAL");
        JsonNode before = getJson("/api/v1/finance/receivables",
                "keyword", "收款审批合同", "size", "50").path("data").path("records").get(0);
        assertThat(before.path("receivedAmount").decimalValue()).isEqualByComparingTo("0");

        approve(result.path("data").path("approvalId").asText(), "同意收款");
        JsonNode after = getJson("/api/v1/finance/receivables",
                "keyword", "收款审批合同", "size", "50").path("data").path("records").get(0);
        assertThat(after.path("receivedAmount").decimalValue()).isEqualByComparingTo("50");
    }

    @Test
    void contractDiscountRequiresApprovalBeforeActivation() throws Exception {
        createFlow("CONTRACT_DISCOUNT", List.of("R_ADMIN"));
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "折扣审批客户_" + suffix(), "type", "COMPANY", "status", 1));
        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "折扣审批合同_" + suffix(),
                "type", "PRODUCT",
                "taxRate", 0,
                "discountAmount", new BigDecimal("50"),
                "items", List.of(Map.of(
                        "productName", "服务A",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "taxRate", 0,
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode pending = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        String contractCode = pending.path("code").asText();
        assertThat(pending.path("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans")
                .path("data").size()).isZero();

        JsonNode instance = approvalByKeyword(contractCode);
        approve(instance.path("id").asText(), "同意折扣");
        JsonNode active = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(active.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(getJson("/api/v1/sales/contracts/" + contractId + "/payment-plans")
                .path("data").size()).isEqualTo(3);
    }

    private void createFlow(String bizType, List<String> roleCodes) throws Exception {
        List<Map<String, String>> steps = roleCodes.stream().map(role -> Map.of("roleCode", role)).toList();
        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", bizType,
                                "name", "测试流程_" + suffix(),
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", steps))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String createOrder(String supplierId, String productId) throws Exception {
        return postForId("/api/v1/purchase/orders", Map.of(
                "supplierId", supplierId,
                "items", List.of(Map.of(
                        "productId", productId,
                        "quantity", new BigDecimal("4"),
                        "unitPrice", new BigDecimal("50")))));
    }

    private void approve(String instanceId, String comment) throws Exception {
        mvc.perform(post("/api/v1/approvals/" + instanceId + "/approve")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", comment))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode approvalByKeyword(String keyword) throws Exception {
        return getJson("/api/v1/approvals", "keyword", keyword, "size", "50")
                .path("data").path("records").get(0);
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        return postJson(url, body).path("data").asText();
    }

    private JsonNode postJson(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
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
