package com.huagong.erp.platform.crm.credit.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.crm.credit.dto.CreditView;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.crm.customer.service.CustomerService;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import com.huagong.erp.platform.sales.payment.service.PaymentPlanService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 客户信用额度：以未收款的收款计划余额作为已占用额度。
 * 信用额度为空或小于等于 0 时视为不限额。
 */
@Service
@RequiredArgsConstructor
public class CreditService {

    private static final BigDecimal ZERO = new BigDecimal("0.0000");

    private final CrmCustomerMapper customerMapper;
    private final CustomerService customerService;
    private final SalPaymentPlanMapper planMapper;

    public CreditView view(Long customerId) {
        customerService.assertVisible(customerId);
        CrmCustomer customer = customerMapper.selectById(customerId);
        return build(customer, outstanding(customerId));
    }

    /**
     * 合同生效前校验信用额度。additional 为本次合同金额。
     */
    public void assertAvailable(Long customerId, BigDecimal additional, String reference) {
        CrmCustomer customer = customerMapper.selectById(customerId);
        if (customer == null) {
            throw BizException.badRequest("客户不存在");
        }
        BigDecimal limit = customer.getCreditLimit();
        if (limit == null || limit.signum() <= 0) {
            return;
        }
        BigDecimal used = usedAmount(customerId);
        BigDecimal requested = additional == null ? ZERO : additional.max(ZERO);
        if (used.add(requested).compareTo(limit) > 0) {
            BigDecimal available = limit.subtract(used).max(ZERO);
            throw BizException.conflict(String.format(
                    "客户信用额度不足（%s）：额度 %s，已占用 %s，本次 %s，可用 %s",
                    reference == null ? customer.getName() : reference,
                    limit.stripTrailingZeros().toPlainString(),
                    used.stripTrailingZeros().toPlainString(),
                    requested.stripTrailingZeros().toPlainString(),
                    available.stripTrailingZeros().toPlainString()));
        }
    }

    public BigDecimal usedAmount(Long customerId) {
        return outstanding(customerId).stream()
                .map(plan -> nz(plan.getAmount()).subtract(nz(plan.getReceivedAmount())))
                .reduce(ZERO, BigDecimal::add);
    }

    private CreditView build(CrmCustomer customer, List<SalPaymentPlan> plans) {
        BigDecimal used = plans.stream()
                .map(plan -> nz(plan.getAmount()).subtract(nz(plan.getReceivedAmount())))
                .reduce(ZERO, BigDecimal::add);
        BigDecimal overdue = plans.stream()
                .filter(plan -> plan.getPlanDate() != null && plan.getPlanDate().isBefore(LocalDate.now()))
                .map(plan -> nz(plan.getAmount()).subtract(nz(plan.getReceivedAmount())))
                .reduce(ZERO, BigDecimal::add);
        BigDecimal limit = customer.getCreditLimit();
        BigDecimal available = limit == null || limit.signum() <= 0 ? null : limit.subtract(used).max(ZERO);
        return new CreditView(customer.getId(), customer.getName(), limit, used, available, overdue,
                plans.size());
    }

    private List<SalPaymentPlan> outstanding(Long customerId) {
        return planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                .eq(SalPaymentPlan::getCustomerId, customerId)
                .ne(SalPaymentPlan::getStatus, PaymentPlanService.PAID));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
