package com.huagong.erp.platform.approval;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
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

@SpringBootTest(properties = {
        "app.approval.enabled=true",
        "app.approval.callback-token=test-callback-token"
})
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

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token;

    @BeforeEach
    void login() throws Exception {
        token = loginToken("admin", "Admin@123");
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
    void expressionConditionsRouteByBizFields() throws Exception {
        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "PURCHASE_ORDER",
                                "name", "表达式流程_" + suffix(),
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", List.of(
                                        Map.of("roleCode", "R_ADMIN",
                                                "conditionExpression",
                                                "bizType = EXPENSE_REIMBURSEMENT"),
                                        Map.of("roleCode", "R_PURCHASE",
                                                "conditionExpression",
                                                "bizType = PURCHASE_ORDER"))))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "PURCHASE_ORDER",
                                "name", "非法表达式_" + suffix(),
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", List.of(Map.of(
                                        "roleCode", "R_ADMIN",
                                        "conditionExpression", "unknownField = 1"))))))
                .andExpect(jsonPath("$.code").value("A0400"));

        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "表达式供应商_" + suffix(), "status", 1));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "表达式产品_" + suffix(), "unit", "袋",
                "purchasePrice", new BigDecimal("10"), "status", 1));
        String orderId = createOrder(supplierId, productId);
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String orderCode = getJson("/api/v1/purchase/orders/" + orderId)
                .path("data").path("code").asText();
        JsonNode instance = approvalByKeyword(orderCode);
        assertThat(instance.path("totalSteps").asInt()).isEqualTo(1);
        assertThat(instance.path("tasks").get(0).path("stepNo").asInt()).isEqualTo(2);
        approve(instance.path("id").asText(), "表达式匹配");
        assertThat(getJson("/api/v1/purchase/orders/" + orderId)
                .path("data").path("status").asText()).isEqualTo("CONFIRMED");
    }

    @Test
    void countersignStepRequiresEveryEligibleUser() throws Exception {
        String suffix = suffix();
        String roleCode = "R_COUNTER_" + suffix;
        long roleId = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status)
                VALUES (?, 1, ?, ?, 'SELF', 0, 1)
                """, roleId, roleCode, "会签角色" + suffix);
        jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (1, ?, 8100)",
                roleId);
        jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (1, ?, 8111)",
                roleId);
        String user1 = "counter1_" + suffix;
        String user2 = "counter2_" + suffix;
        String outsider = "counter_out_" + suffix;
        createUser(user1, roleId);
        createUser(user2, roleId);
        createUser(outsider, null);

        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "PURCHASE_ORDER",
                                "name", "会签流程_" + suffix,
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", List.of(Map.of(
                                        "roleCode", roleCode,
                                        "approvalMode", "ALL"))))))
                .andExpect(jsonPath("$.code").value("0000"));

        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "会签供应商_" + suffix, "status", 1));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "会签产品_" + suffix, "unit", "袋",
                "purchasePrice", new BigDecimal("10"), "status", 1));
        String orderId = createOrder(supplierId, productId);
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String orderCode = getJson("/api/v1/purchase/orders/" + orderId)
                .path("data").path("code").asText();

        JsonNode instance = approvalByKeyword(orderCode);
        String instanceId = instance.path("id").asText();
        assertThat(instance.path("totalSteps").asInt()).isEqualTo(1);
        assertThat(instance.path("tasks").size()).isEqualTo(2);
        for (JsonNode task : instance.path("tasks")) {
            assertThat(task.path("approvalMode").asText()).isEqualTo("ALL");
            assertThat(task.path("approverId").isNull()).isFalse();
        }

        String user1Token = loginToken(user1, "Secret@123");
        String user2Token = loginToken(user2, "Secret@123");
        String outsiderToken = loginToken(outsider, "Secret@123");
        mvc.perform(post("/api/v1/approvals/" + instanceId + "/approve")
                        .header(AUTH, "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "无权"))))
                .andExpect(jsonPath("$.code").value("A0403"));

        decideAs(instanceId, user1Token, true, "会签A通过");
        JsonNode afterFirst = getJsonAs("/api/v1/approvals/" + instanceId, user1Token).path("data");
        assertThat(afterFirst.path("status").asText()).isEqualTo("PENDING");
        assertThat(afterFirst.path("canApprove").asBoolean()).isFalse();
        JsonNode secondView = getJsonAs("/api/v1/approvals/" + instanceId, user2Token).path("data");
        assertThat(secondView.path("canApprove").asBoolean()).isTrue();

        decideAs(instanceId, user2Token, true, "会签B通过");
        assertThat(getJson("/api/v1/approvals/" + instanceId)
                .path("data").path("status").asText()).isEqualTo("APPROVED");
        assertThat(getJson("/api/v1/purchase/orders/" + orderId)
                .path("data").path("status").asText()).isEqualTo("CONFIRMED");

        String rejectedOrderId = createOrder(supplierId, productId);
        mvc.perform(post("/api/v1/purchase/orders/" + rejectedOrderId + "/confirm")
                        .header(AUTH, "Bearer " + token));
        String rejectedCode = getJson("/api/v1/purchase/orders/" + rejectedOrderId)
                .path("data").path("code").asText();
        String rejectedInstance = approvalByKeyword(rejectedCode).path("id").asText();
        decideAs(rejectedInstance, user1Token, false, "会签驳回");

        JsonNode rejectedView = getJson("/api/v1/approvals/" + rejectedInstance).path("data");
        assertThat(rejectedView.path("status").asText()).isEqualTo("REJECTED");
        List<String> statuses = new java.util.ArrayList<>();
        rejectedView.path("tasks").forEach(task -> statuses.add(task.path("status").asText()));
        assertThat(statuses).containsExactlyInAnyOrder("REJECTED", "CANCELLED");
        assertThat(getJson("/api/v1/purchase/orders/" + rejectedOrderId)
                .path("data").path("status").asText()).isEqualTo("DRAFT");
    }

    @Test
    void ratioCountersignAdvancesWhenThresholdReached() throws Exception {
        String suffix = suffix();
        String roleCode = "R_RATIO_" + suffix;
        long roleId = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status)
                VALUES (?, 1, ?, ?, 'SELF', 0, 1)
                """, roleId, roleCode, "比例会签角色" + suffix);
        jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (1, ?, 8100)",
                roleId);
        jdbc.update("INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES (1, ?, 8111)",
                roleId);
        String user1 = "ratio1_" + suffix;
        String user2 = "ratio2_" + suffix;
        createUser(user1, roleId);
        createUser(user2, roleId);

        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "PURCHASE_ORDER",
                                "name", "比例会签流程_" + suffix,
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", List.of(Map.of(
                                        "roleCode", roleCode,
                                        "approvalMode", "RATIO",
                                        "approvalRatio", new BigDecimal("50")))))))
                .andExpect(jsonPath("$.code").value("0000"));

        String supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "比例会签供应商_" + suffix, "status", 1));
        String productId = postForId("/api/v1/inventory/products", Map.of(
                "name", "比例会签产品_" + suffix, "unit", "袋",
                "purchasePrice", new BigDecimal("10"), "status", 1));
        String orderId = createOrder(supplierId, productId);
        mvc.perform(post("/api/v1/purchase/orders/" + orderId + "/confirm")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String orderCode = getJson("/api/v1/purchase/orders/" + orderId)
                .path("data").path("code").asText();

        JsonNode instance = approvalByKeyword(orderCode);
        String instanceId = instance.path("id").asText();
        assertThat(instance.path("tasks").size()).isEqualTo(2);
        for (JsonNode task : instance.path("tasks")) {
            assertThat(task.path("approvalMode").asText()).isEqualTo("RATIO");
        }
        decideAs(instanceId, loginToken(user1, "Secret@123"), true, "比例通过");
        assertThat(getJson("/api/v1/approvals/" + instanceId)
                .path("data").path("status").asText()).isEqualTo("APPROVED");
        assertThat(getJson("/api/v1/purchase/orders/" + orderId)
                .path("data").path("status").asText()).isEqualTo("CONFIRMED");
    }

    @Test
    void conditionTesterEvaluatesBooleanExpressions() throws Exception {
        mvc.perform(post("/api/v1/approval-flows/condition-test")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expression", "(amount > 1000 OR payload.urgent = true)"
                                        + " AND bizType = PURCHASE_ORDER",
                                "bizType", "PURCHASE_ORDER",
                                "bizNo", "CG-TEST",
                                "amount", new BigDecimal("1500"),
                                "payload", Map.of("urgent", "true")))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data").value(true));

        mvc.perform(post("/api/v1/approval-flows/condition-test")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expression", "amount > 1000 AND (bizType = PURCHASE_ORDER",
                                "bizType", "PURCHASE_ORDER",
                                "amount", new BigDecimal("1500")))))
                .andExpect(jsonPath("$.code").value("A0400"));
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
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "PURCHASE", "invoiceType", "NORMAL",
                "invoiceNo", "PINV-" + suffix(), "partnerId", supplierId,
                "purchaseOrderId", orderId, "invoiceDate", "2026-12-10",
                "totalAmount", new BigDecimal("200"), "taxRate", new BigDecimal("0.13")));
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

    @Test
    void internalDecisionCallbackRequiresToken() throws Exception {
        mvc.perform(post("/internal/approval/decisions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "UNKNOWN_CALLBACK",
                                "bizId", 1,
                                "approved", true))))
                .andExpect(status().isUnauthorized());

        long instanceId = System.nanoTime();
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/internal/approval/decisions")
                            .header("X-Internal-Token", "test-callback-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "bizType", "UNKNOWN_CALLBACK",
                                    "bizId", 1,
                                    "instanceId", instanceId,
                                    "approved", true,
                                    "comment", "ok",
                                    "payload", "{}"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("0000"));
        }
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_approval_callback_receipt WHERE instance_id = ?",
                Integer.class, instanceId)).isEqualTo(1);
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

    private long createUser(String username, Long roleId) {
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, status)
                VALUES (?, 1, ?, ?, ?, 1)
                """, id, username, passwordEncoder.encode("Secret@123"), username);
        if (roleId != null) {
            jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)",
                    id, roleId);
        }
        return id;
    }

    private String loginToken(String userName, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", userName, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private void decideAs(String instanceId, String userToken, boolean approved, String comment)
            throws Exception {
        mvc.perform(post("/api/v1/approvals/" + instanceId + (approved ? "/approve" : "/reject"))
                        .header(AUTH, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", comment))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode getJsonAs(String url, String userToken) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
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
