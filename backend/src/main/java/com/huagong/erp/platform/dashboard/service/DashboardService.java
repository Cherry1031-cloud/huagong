package com.huagong.erp.platform.dashboard.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.dashboard.dto.DashboardSummary;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final CrmCustomerMapper customerMapper;
    private final SalContractMapper contractMapper;
    private final SalPaymentPlanMapper planMapper;
    private final DataScopeService dataScopeService;

    public DashboardSummary summary() {
        var customerWrapper = Wrappers.<CrmCustomer>lambdaQuery();
        dataScopeService.apply(customerWrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        long customerCount = customerMapper.selectCount(customerWrapper);

        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        var newCustomerWrapper = Wrappers.<CrmCustomer>lambdaQuery()
                .ge(CrmCustomer::getCreatedAt, monthStart);
        dataScopeService.apply(newCustomerWrapper, CrmCustomer::getDeptId, CrmCustomer::getOwnerId);
        long newCustomerCount = customerMapper.selectCount(newCustomerWrapper);

        var contractWrapper = Wrappers.<SalContract>lambdaQuery();
        dataScopeService.apply(contractWrapper, SalContract::getDeptId, SalContract::getOwnerId);
        List<SalContract> contracts = contractMapper.selectList(contractWrapper);
        long contractCount = contracts.size();
        BigDecimal contractAmount = contracts.stream()
                .map(SalContract::getTotalAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Set<Long> contractIds = contracts.stream().map(SalContract::getId).collect(Collectors.toSet());
        BigDecimal receivable = BigDecimal.ZERO;
        BigDecimal overdue = BigDecimal.ZERO;
        if (!contractIds.isEmpty()) {
            List<SalPaymentPlan> plans = planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                    .in(SalPaymentPlan::getContractId, contractIds));
            LocalDate today = LocalDate.now();
            for (SalPaymentPlan plan : plans) {
                BigDecimal amount = plan.getAmount() == null ? BigDecimal.ZERO : plan.getAmount();
                BigDecimal received = plan.getReceivedAmount() == null ? BigDecimal.ZERO : plan.getReceivedAmount();
                BigDecimal remaining = amount.subtract(received);
                if (remaining.compareTo(BigDecimal.ZERO) > 0) {
                    receivable = receivable.add(remaining);
                    if (plan.getPlanDate() != null && plan.getPlanDate().isBefore(today)) {
                        overdue = overdue.add(remaining);
                    }
                }
            }
        }

        return new DashboardSummary(
                customerCount,
                newCustomerCount,
                contractCount,
                scale(contractAmount),
                scale(receivable),
                scale(overdue));
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}
