package com.huagong.erp.platform.finance.statement.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.finance.payable.entity.FinPayable;
import com.huagong.erp.platform.finance.payable.mapper.FinPayableMapper;
import com.huagong.erp.platform.finance.statement.dto.CustomerStatementView;
import com.huagong.erp.platform.finance.statement.dto.StatementLine;
import com.huagong.erp.platform.finance.statement.dto.SupplierStatementView;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StatementService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final CrmCustomerMapper customerMapper;
    private final PurSupplierMapper supplierMapper;
    private final SalContractMapper contractMapper;
    private final SalPaymentPlanMapper planMapper;
    private final FinPayableMapper payableMapper;

    public CustomerStatementView customerStatement(Long customerId, LocalDate from, LocalDate to) {
        CrmCustomer customer = customerMapper.selectById(customerId);
        if (customer == null) {
            throw BizException.notFound("客户不存在");
        }
        List<Long> contractIds = contractMapper.selectList(Wrappers.<SalContract>lambdaQuery()
                        .eq(SalContract::getCustomerId, customerId))
                .stream().map(SalContract::getId).toList();
        Map<Long, SalContract> contracts = contractIds.isEmpty()
                ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, contract -> contract));

        var wrapper = Wrappers.<SalPaymentPlan>lambdaQuery()
                .and(w -> {
                    w.eq(SalPaymentPlan::getCustomerId, customerId);
                    if (!contractIds.isEmpty()) {
                        w.or().in(SalPaymentPlan::getContractId, contractIds);
                    }
                });
        if (from != null) {
            wrapper.ge(SalPaymentPlan::getPlanDate, from);
        }
        if (to != null) {
            wrapper.le(SalPaymentPlan::getPlanDate, to);
        }
        wrapper.orderByAsc(SalPaymentPlan::getPlanDate).orderByAsc(SalPaymentPlan::getId);
        List<SalPaymentPlan> plans = planMapper.selectList(wrapper);

        LocalDate today = LocalDate.now();
        List<StatementLine> lines = plans.stream().map(plan -> {
            SalContract contract = plan.getContractId() == null ? null : contracts.get(plan.getContractId());
            String code = contract != null ? contract.getCode()
                    : (plan.getSourceNo() == null ? "期初应收" : plan.getSourceNo());
            String title = contract != null ? contract.getTitle() : "期初应收";
            BigDecimal amount = plan.getAmount() == null ? ZERO : plan.getAmount();
            BigDecimal received = plan.getReceivedAmount() == null ? ZERO : plan.getReceivedAmount();
            return new StatementLine(code, title, plan.getPlanDate(), amount, received,
                    amount.subtract(received), receivableStatus(plan, received, today));
        }).toList();
        BigDecimal total = lines.stream().map(StatementLine::amount).reduce(ZERO, BigDecimal::add);
        BigDecimal received = lines.stream().map(StatementLine::received).reduce(ZERO, BigDecimal::add);
        return new CustomerStatementView(customerId, customer.getName(), from, to,
                total, received, total.subtract(received), lines);
    }

    public SupplierStatementView supplierStatement(Long supplierId, LocalDate from, LocalDate to) {
        PurSupplier supplier = supplierMapper.selectById(supplierId);
        if (supplier == null) {
            throw BizException.notFound("供应商不存在");
        }
        var wrapper = Wrappers.<FinPayable>lambdaQuery().eq(FinPayable::getSupplierId, supplierId);
        if (from != null) {
            wrapper.ge(FinPayable::getDueDate, from);
        }
        if (to != null) {
            wrapper.le(FinPayable::getDueDate, to);
        }
        wrapper.orderByAsc(FinPayable::getDueDate).orderByAsc(FinPayable::getId);
        List<FinPayable> payables = payableMapper.selectList(wrapper);
        LocalDate today = LocalDate.now();
        List<StatementLine> lines = payables.stream().map(payable -> {
            BigDecimal total = payable.getTotalAmount() == null ? ZERO : payable.getTotalAmount();
            BigDecimal paid = payable.getPaidAmount() == null ? ZERO : payable.getPaidAmount();
            return new StatementLine(payable.getOrderCode(),
                    payable.getSourceType() != null && "OPENING".equals(payable.getSourceType())
                            ? "期初应付" : "采购应付",
                    payable.getDueDate(), total, paid, total.subtract(paid),
                    payableStatus(payable, today));
        }).toList();
        BigDecimal total = lines.stream().map(StatementLine::amount).reduce(ZERO, BigDecimal::add);
        BigDecimal paid = lines.stream().map(StatementLine::received).reduce(ZERO, BigDecimal::add);
        return new SupplierStatementView(supplierId, supplier.getName(), from, to,
                total, paid, total.subtract(paid), lines);
    }

    private String receivableStatus(SalPaymentPlan plan, BigDecimal received, LocalDate today) {
        if ("PAID".equals(plan.getStatus())) return "已收款";
        if (plan.getPlanDate() != null && plan.getPlanDate().isBefore(today)) return "已逾期";
        if (received.signum() > 0) return "部分收款";
        return "待收款";
    }

    private String payableStatus(FinPayable payable, LocalDate today) {
        if ("PAID".equals(payable.getStatus())) return "已付清";
        if (payable.getDueDate() != null && payable.getDueDate().isBefore(today)) return "已逾期";
        if ("PARTIAL".equals(payable.getStatus())) return "部分付款";
        return "未付款";
    }
}
