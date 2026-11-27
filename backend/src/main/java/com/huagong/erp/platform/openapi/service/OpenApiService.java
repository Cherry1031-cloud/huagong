package com.huagong.erp.platform.openapi.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.openapi.dto.OpenContractView;
import com.huagong.erp.platform.openapi.dto.OpenCustomerView;
import com.huagong.erp.platform.openapi.dto.OpenReceivableView;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OpenApiService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final CrmCustomerMapper customerMapper;
    private final SalContractMapper contractMapper;
    private final SalPaymentPlanMapper planMapper;

    public PageResult<OpenCustomerView> customers(PageParam query) {
        var wrapper = Wrappers.<CrmCustomer>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(CrmCustomer::getName, keyword)
                    .or().like(CrmCustomer::getCode, keyword)
                    .or().like(CrmCustomer::getPhone, keyword));
        }
        wrapper.orderByDesc(CrmCustomer::getId);
        Page<CrmCustomer> page = customerMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream()
                .map(item -> new OpenCustomerView(item.getId(), item.getCode(), item.getName(),
                        item.getLevel(), item.getPhone(), item.getStatus(), item.getCreatedAt()))
                .toList(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<OpenContractView> contracts(PageParam query) {
        var wrapper = Wrappers.<SalContract>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SalContract::getCode, keyword).or().like(SalContract::getTitle, keyword));
        }
        wrapper.orderByDesc(SalContract::getId);
        Page<SalContract> page = contractMapper.selectPage(query.toPage(), wrapper);
        Set<Long> customerIds = page.getRecords().stream().map(SalContract::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        return new PageResult<>(page.getRecords().stream()
                .map(item -> new OpenContractView(item.getId(), item.getCode(), item.getTitle(),
                        names.get(item.getCustomerId()), item.getStatus(), item.getCurrency(),
                        item.getTotalAmount(), item.getBaseTotalAmount(), item.getSignDate()))
                .toList(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public PageResult<OpenReceivableView> receivables(PageParam query) {
        var wrapper = Wrappers.<SalPaymentPlan>lambdaQuery()
                .ne(SalPaymentPlan::getStatus, "PAID")
                .orderByAsc(SalPaymentPlan::getPlanDate).orderByAsc(SalPaymentPlan::getId);
        Page<SalPaymentPlan> page = planMapper.selectPage(query.toPage(), wrapper);
        Set<Long> contractIds = page.getRecords().stream().map(SalPaymentPlan::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SalContract> contracts = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, item -> item));
        Set<Long> customerIds = page.getRecords().stream().map(SalPaymentPlan::getCustomerId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> names = customerIds.isEmpty() ? Map.of()
                : customerMapper.selectBatchIds(customerIds).stream()
                        .collect(Collectors.toMap(CrmCustomer::getId, CrmCustomer::getName));
        List<OpenReceivableView> records = page.getRecords().stream().map(plan -> {
            SalContract contract = contracts.get(plan.getContractId());
            BigDecimal amount = plan.getAmount() == null ? ZERO : plan.getAmount();
            BigDecimal received = plan.getReceivedAmount() == null ? ZERO : plan.getReceivedAmount();
            return new OpenReceivableView(plan.getId(),
                    contract == null ? plan.getSourceNo() : contract.getCode(),
                    names.get(plan.getCustomerId()), plan.getPlanDate(), amount, received,
                    amount.subtract(received), plan.getStatus());
        }).toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }
}
