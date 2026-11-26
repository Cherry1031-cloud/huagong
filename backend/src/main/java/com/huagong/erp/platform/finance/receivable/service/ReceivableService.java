package com.huagong.erp.platform.finance.receivable.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.finance.receivable.dto.ReceivableQuery;
import com.huagong.erp.platform.finance.receivable.dto.ReceivableView;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.dto.ReceiveRequest;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import com.huagong.erp.platform.sales.payment.service.PaymentPlanService;
import lombok.RequiredArgsConstructor;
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
        wrapper.orderByAsc(SalPaymentPlan::getPlanDate).orderByAsc(SalPaymentPlan::getId);

        Page<SalPaymentPlan> page = planMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public void receive(Long id, ReceiveRequest request) {
        paymentPlanService.receive(id, request);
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
