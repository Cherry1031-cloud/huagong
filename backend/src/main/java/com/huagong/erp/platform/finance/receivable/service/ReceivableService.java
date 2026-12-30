package com.huagong.erp.platform.finance.receivable.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.finance.receivable.dto.ReceivableQuery;
import com.huagong.erp.platform.finance.receivable.dto.ReceiveResult;
import com.huagong.erp.platform.finance.receivable.dto.ReceivableView;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.dto.ReceiveRequest;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import com.huagong.erp.platform.sales.payment.service.PaymentPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReceivableService {

    private static final BigDecimal ZERO = new BigDecimal("0.0000");

    private final SalPaymentPlanMapper planMapper;
    private final SalContractMapper contractMapper;
    private final CrmCustomerMapper customerMapper;
    private final PaymentPlanService paymentPlanService;
    private final ApprovalService approvalService;
    private final ObjectMapper objectMapper;
    private final com.huagong.erp.platform.company.service.CompanyService companyService;
    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final JdbcTemplate jdbc;

    public PageResult<ReceivableView> page(ReceivableQuery query) {
        var wrapper = Wrappers.<SalPaymentPlan>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            Set<Long> customerIds = customerMapper.selectList(Wrappers.<CrmCustomer>lambdaQuery()
                            .like(CrmCustomer::getName, keyword))
                    .stream().map(CrmCustomer::getId).collect(Collectors.toSet());
            List<Long> contractIds = contractMapper.selectList(Wrappers.<SalContract>lambdaQuery()
                            .and(w -> {
                                w.like(SalContract::getCode, keyword).or().like(SalContract::getTitle, keyword);
                                if (!customerIds.isEmpty()) {
                                    w.or().in(SalContract::getCustomerId, customerIds);
                                }
                            }))
                    .stream().map(SalContract::getId).toList();
            wrapper.and(w -> {
                w.like(SalPaymentPlan::getSourceNo, keyword);
                if (!contractIds.isEmpty()) {
                    w.or().in(SalPaymentPlan::getContractId, contractIds);
                }
                if (!customerIds.isEmpty()) {
                    w.or(x -> x.eq(SalPaymentPlan::getSourceType, "OPENING")
                            .in(SalPaymentPlan::getCustomerId, customerIds));
                }
            });
        }

        LocalDate today = LocalDate.now();
        String status = query.getStatus();
        if (PaymentPlanService.PAID.equals(status)) {
            wrapper.eq(SalPaymentPlan::getStatus, PaymentPlanService.PAID);
        } else if (PaymentPlanService.OVERDUE.equals(status)) {
            wrapper.ne(SalPaymentPlan::getStatus, PaymentPlanService.PAID)
                    .isNotNull(SalPaymentPlan::getPlanDate)
                    .lt(SalPaymentPlan::getPlanDate, today);
        } else if (PaymentPlanService.PARTIAL.equals(status)) {
            wrapper.ne(SalPaymentPlan::getStatus, PaymentPlanService.PAID)
                    .and(w -> w.isNull(SalPaymentPlan::getPlanDate).or().ge(SalPaymentPlan::getPlanDate, today))
                    .gt(SalPaymentPlan::getReceivedAmount, ZERO);
        } else if (PaymentPlanService.PENDING.equals(status)) {
            wrapper.ne(SalPaymentPlan::getStatus, PaymentPlanService.PAID)
                    .and(w -> w.isNull(SalPaymentPlan::getPlanDate).or().ge(SalPaymentPlan::getPlanDate, today))
                    .and(w -> w.isNull(SalPaymentPlan::getReceivedAmount).or().eq(SalPaymentPlan::getReceivedAmount, ZERO));
        }
        String scope = dataScopeService.conditionSql("dept_id", "owner_id");
        if (scope != null) {
            long tenant = com.huagong.erp.common.tenant.TenantContext.getOrDefault();
            String contractSub = "select id from sal_contract where tenant_id = " + tenant
                    + " and deleted_at is null and " + scope;
            String customerSub = "select id from crm_customer where tenant_id = " + tenant
                    + " and deleted_at is null and " + scope;
            wrapper.and(w -> w.inSql(SalPaymentPlan::getContractId, contractSub)
                    .or(x -> x.isNull(SalPaymentPlan::getContractId)
                            .inSql(SalPaymentPlan::getCustomerId, customerSub)));
        }
        wrapper.orderByAsc(SalPaymentPlan::getPlanDate).orderByAsc(SalPaymentPlan::getId);

        Page<SalPaymentPlan> page = planMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    private SalPaymentPlan requirePlanVisible(Long id) {
        return requirePlanVisible(id, false);
    }

    private SalPaymentPlan requirePlanVisible(Long id, boolean forUpdate) {
        SalPaymentPlan plan = forUpdate
                ? planMapper.selectOne(Wrappers.<SalPaymentPlan>lambdaQuery()
                        .eq(SalPaymentPlan::getId, id).last("FOR UPDATE"))
                : planMapper.selectById(id);
        if (plan == null) {
            throw com.huagong.erp.common.exception.BizException.notFound("收款计划不存在");
        }
        if (plan.getContractId() != null) {
            SalContract contract = contractMapper.selectById(plan.getContractId());
            if (contract != null) {
                companyService.assertAccess(contract.getCompanyId());
                dataScopeService.assertCanAccess(contract.getDeptId(), contract.getOwnerId());
                return plan;
            }
        }
        if (plan.getCustomerId() != null) {
            CrmCustomer customer = customerMapper.selectById(plan.getCustomerId());
            if (customer != null) {
                companyService.assertAccess(customer.getCompanyId());
                dataScopeService.assertCanAccess(customer.getDeptId(), customer.getOwnerId());
            }
        }
        return plan;
    }

    @Transactional
    public ReceiveResult receive(Long id, ReceiveRequest request) {
        // Lock the plan row before checking/starting approval so concurrent submissions
        // cannot both create a PENDING RECEIVABLE_RECEIVE approval instance.
        SalPaymentPlan plan = requirePlanVisible(id, true);
        BigDecimal amount = plan.getAmount() == null ? ZERO : plan.getAmount();
        BigDecimal received = plan.getReceivedAmount() == null ? ZERO : plan.getReceivedAmount();
        if (received.compareTo(amount) >= 0) {
            throw com.huagong.erp.common.exception.BizException.conflict("该期已收款完成");
        }
        if (request.amount().compareTo(amount.subtract(received)) > 0) {
            throw com.huagong.erp.common.exception.BizException.badRequest("收款金额超过未收金额");
        }
        String reference = reference(plan);
        String payload;
        try {
            payload = objectMapper.writeValueAsString(request);
        } catch (JacksonException e) {
            throw com.huagong.erp.common.exception.BizException.badRequest("收款参数序列化失败");
        }
        Long approvalId = approvalService.start("RECEIVABLE_RECEIVE", plan.getId(), reference,
                "收款审批：" + reference + " 第 " + plan.getSeq() + " 期", request.amount(), payload);
        if (approvalId != null) {
            return new ReceiveResult("PENDING_APPROVAL", approvalId);
        }
        paymentPlanService.receive(id, request);
        SalPaymentPlan updated = planMapper.selectById(id);
        return new ReceiveResult(updated != null
                && PaymentPlanService.PAID.equals(updated.getStatus()) ? "PAID" : "PARTIAL", null);
    }

    @EventListener
    @Transactional
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"RECEIVABLE_RECEIVE".equals(event.bizType()) || !event.approved()) {
            return;
        }
        ReceiveRequest request;
        try {
            request = objectMapper.readValue(event.payload(), ReceiveRequest.class);
        } catch (JacksonException e) {
            throw com.huagong.erp.common.exception.BizException.badRequest("审批收款参数解析失败");
        }
        // Attribute the receipt to the employee who applied for the collection, not the approver
        // who happened to click approve (PaymentPlanService defaults to CurrentUser).
        Long applicantId = null;
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT applicant_id FROM sys_approval_instance
                 WHERE tenant_id = ? AND biz_type = 'RECEIVABLE_RECEIVE' AND biz_id = ? AND status = 'APPROVED'
                 ORDER BY completed_at DESC, id DESC LIMIT 1
                """, com.huagong.erp.common.tenant.TenantContext.getOrDefault(), event.bizId());
        if (!rows.isEmpty() && rows.get(0).get("applicant_id") != null) {
            applicantId = ((Number) rows.get(0).get("applicant_id")).longValue();
        }
        if (applicantId == null && com.huagong.erp.platform.auth.security.CurrentUser.get() != null) {
            applicantId = com.huagong.erp.platform.auth.security.CurrentUser.get().id();
        }
        paymentPlanService.receive(event.bizId(), request, applicantId);
    }

    private String reference(SalPaymentPlan plan) {
        if (plan.getContractId() != null) {
            SalContract contract = contractMapper.selectById(plan.getContractId());
            if (contract != null) {
                return contract.getCode();
            }
        }
        return plan.getSourceNo() == null ? "期初应收" : plan.getSourceNo();
    }

    private List<ReceivableView> toViews(List<SalPaymentPlan> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> contractIds = records.stream().map(SalPaymentPlan::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SalContract> contracts = contractIds.isEmpty()
                ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, contract -> contract));
        Set<Long> customerIds = java.util.stream.Stream.concat(
                        contracts.values().stream().map(SalContract::getCustomerId),
                        records.stream().map(SalPaymentPlan::getCustomerId))
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, CrmCustomer> customers = customerIds.isEmpty()
                ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, customer -> customer));

        LocalDate today = LocalDate.now();
        return records.stream().map(plan -> {
            SalContract contract = plan.getContractId() == null ? null : contracts.get(plan.getContractId());
            Long customerId = contract == null ? plan.getCustomerId() : contract.getCustomerId();
            CrmCustomer customer = customerId == null ? null : customers.get(customerId);
            BigDecimal amount = plan.getAmount() == null ? ZERO : plan.getAmount();
            BigDecimal received = plan.getReceivedAmount() == null ? ZERO : plan.getReceivedAmount();
            String status;
            if (PaymentPlanService.PAID.equals(plan.getStatus())) {
                status = PaymentPlanService.PAID;
            } else if (plan.getPlanDate() != null && plan.getPlanDate().isBefore(today)) {
                status = PaymentPlanService.OVERDUE;
            } else if (received.compareTo(ZERO) > 0) {
                status = PaymentPlanService.PARTIAL;
            } else {
                status = PaymentPlanService.PENDING;
            }
            String contractCode = contract != null ? contract.getCode()
                    : (plan.getSourceNo() == null ? "期初应收" : plan.getSourceNo());
            String contractTitle = contract != null ? contract.getTitle() : "期初应收";
            return new ReceivableView(plan.getId(), plan.getContractId(),
                    contractCode, contractTitle,
                    customer == null ? null : customer.getName(),
                    plan.getSeq(), plan.getPlanDate(), amount, received, amount.subtract(received),
                    status, plan.getRemark());
        }).toList();
    }
}
