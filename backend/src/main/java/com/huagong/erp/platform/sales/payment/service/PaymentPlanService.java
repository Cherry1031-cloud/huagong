package com.huagong.erp.platform.sales.payment.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.finance.ledger.service.LedgerPostingService;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.dto.PaymentPlanRequest;
import com.huagong.erp.platform.sales.payment.dto.PaymentPlanView;
import com.huagong.erp.platform.sales.payment.dto.ReceiveRequest;
import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.entity.SalReceiptRecord;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
import com.huagong.erp.platform.sales.payment.mapper.SalReceiptRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentPlanService {

    public static final String PENDING = "PENDING";
    public static final String PARTIAL = "PARTIAL";
    public static final String PAID = "PAID";
    public static final String OVERDUE = "OVERDUE";

    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private static final int[] RATIOS = {30, 60, 10};
    private static final int[] DAY_OFFSETS = {0, 30, 60};

    private final SalPaymentPlanMapper planMapper;
    private final SalContractMapper contractMapper;
    private final SalReceiptRecordMapper receiptRecordMapper;
    private final EmployeeDirectory employeeDirectory;
    private final LedgerPostingService ledgerPostingService;
    private final DataScopeService dataScopeService;

    public List<PaymentPlanView> listByContract(Long contractId) {
        requireVisibleContract(contractId);
        return planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                        .eq(SalPaymentPlan::getContractId, contractId)
                        .orderByAsc(SalPaymentPlan::getSeq)
                        .orderByAsc(SalPaymentPlan::getId))
                .stream().map(this::toView).toList();
    }

    @Transactional
    public Long create(Long contractId, PaymentPlanRequest request) {
        SalContract contract = requireVisibleContract(contractId);
        BigDecimal planned = plannedTotal(contractId, null);
        if (planned.add(request.amount()).compareTo(contract.getTotalAmount()) > 0) {
            throw BizException.conflict("收款计划金额超过合同总额");
        }
        int seq = nextSeq(contractId);

        SalPaymentPlan plan = new SalPaymentPlan();
        plan.setContractId(contractId);
        plan.setSourceType("CONTRACT");
        plan.setCustomerId(contract.getCustomerId());
        plan.setSeq(seq);
        plan.setPlanDate(request.planDate());
        plan.setRatio(request.ratio() == null ? ZERO : request.ratio());
        plan.setAmount(request.amount());
        plan.setReceivedAmount(ZERO);
        plan.setStatus(PENDING);
        plan.setRemark(request.remark());
        planMapper.insert(plan);
        return plan.getId();
    }

    @Transactional
    public void update(Long id, PaymentPlanRequest request) {
        SalPaymentPlan plan = requirePlan(id);
        SalContract contract = requireVisibleContract(plan.getContractId());
        if (request.amount().compareTo(plan.getReceivedAmount()) < 0) {
            throw BizException.badRequest("计划金额不能小于已收金额");
        }
        BigDecimal planned = plannedTotal(plan.getContractId(), id);
        if (planned.add(request.amount()).compareTo(contract.getTotalAmount()) > 0) {
            throw BizException.conflict("收款计划金额超过合同总额");
        }
        plan.setPlanDate(request.planDate());
        plan.setRatio(request.ratio() == null ? ZERO : request.ratio());
        plan.setAmount(request.amount());
        plan.setRemark(request.remark());
        planMapper.updateById(plan);
    }

    @Transactional
    public void delete(Long id) {
        SalPaymentPlan plan = requirePlan(id);
        if (plan.getReceivedAmount() != null && plan.getReceivedAmount().compareTo(ZERO) > 0) {
            throw BizException.conflict("已有收款记录，不能删除");
        }
        planMapper.deleteById(id);
    }

    @Transactional
    public void receive(Long id, ReceiveRequest request) {
        receive(id, request, CurrentUser.require().id());
    }

    /**
     * @param receivedByUserId user who initiated/collected the receipt; when executed after
     *                         approval this is the original applicant, not the approver.
     */
    @Transactional
    public void receive(Long id, ReceiveRequest request, Long receivedByUserId) {
        SalPaymentPlan plan = requirePlanForUpdate(id);
        BigDecimal amount = plan.getAmount() == null ? ZERO : plan.getAmount();
        BigDecimal already = plan.getReceivedAmount() == null ? ZERO : plan.getReceivedAmount();
        BigDecimal remaining = amount.subtract(already);
        if (request.amount().compareTo(remaining) > 0) {
            throw BizException.badRequest("收款金额超过未收金额");
        }
        BigDecimal received = already.add(request.amount());
        plan.setReceivedAmount(received);
        plan.setStatus(received.compareTo(amount) >= 0 ? PAID : PARTIAL);
        if (request.remark() != null && !request.remark().isBlank()) {
            plan.setRemark(request.remark());
        }
        if (planMapper.updateById(plan) == 0) {
            throw BizException.conflict("收款计划已被其他操作修改，请刷新后重试");
        }

        SalReceiptRecord receipt = new SalReceiptRecord();
        receipt.setPlanId(plan.getId());
        receipt.setContractId(plan.getContractId());
        receipt.setCustomerId(plan.getCustomerId());
        receipt.setAmount(request.amount());
        Long receivedBy = receivedByUserId != null ? receivedByUserId : CurrentUser.require().id();
        receipt.setReceivedBy(receivedBy);
        employeeDirectory.fill(receipt, receivedBy);
        receipt.setReceivedAt(java.time.LocalDateTime.now());
        receipt.setReceiveDate(LocalDate.now());
        receipt.setRemark(request.remark());
        receiptRecordMapper.insert(receipt);
        SalContract contract = receipt.getContractId() == null ? null : contractMapper.selectById(receipt.getContractId());
        Long receiptCompany = contract == null ? null : contract.getCompanyId();
        ledgerPostingService.postSalesReceipt(receipt, receiptCompany);
    }

    @Transactional
    public void generateDefault(SalContract contract) {
        Long count = planMapper.selectCount(Wrappers.<SalPaymentPlan>lambdaQuery()
                .eq(SalPaymentPlan::getContractId, contract.getId()));
        if (count != null && count > 0) {
            return;
        }
        BigDecimal total = contract.getTotalAmount();
        if (total == null || total.compareTo(ZERO) <= 0) {
            return;
        }

        LocalDate base = contract.getSignDate() == null ? LocalDate.now() : contract.getSignDate();
        BigDecimal accumulated = ZERO;
        for (int i = 0; i < RATIOS.length; i++) {
            BigDecimal amount = total.multiply(new BigDecimal(RATIOS[i]))
                    .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
            if (i == RATIOS.length - 1) {
                amount = total.subtract(accumulated);
            }
            accumulated = accumulated.add(amount);

            SalPaymentPlan plan = new SalPaymentPlan();
            plan.setContractId(contract.getId());
            plan.setSourceType("CONTRACT");
            plan.setCustomerId(contract.getCustomerId());
            plan.setSeq(i + 1);
            plan.setPlanDate(base.plusDays(DAY_OFFSETS[i]));
            plan.setRatio(new BigDecimal(RATIOS[i]));
            plan.setAmount(amount);
            plan.setReceivedAmount(ZERO);
            plan.setStatus(PENDING);
            planMapper.insert(plan);
        }
    }

    private int nextSeq(Long contractId) {
        List<SalPaymentPlan> plans = planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                .eq(SalPaymentPlan::getContractId, contractId));
        return plans.stream().map(SalPaymentPlan::getSeq).filter(java.util.Objects::nonNull)
                .max(Integer::compareTo).orElse(0) + 1;
    }

    private BigDecimal plannedTotal(Long contractId, Long excludeId) {
        return planMapper.selectList(Wrappers.<SalPaymentPlan>lambdaQuery()
                        .eq(SalPaymentPlan::getContractId, contractId)
                        .ne(excludeId != null, SalPaymentPlan::getId, excludeId))
                .stream().map(SalPaymentPlan::getAmount).filter(java.util.Objects::nonNull)
                .reduce(ZERO, BigDecimal::add);
    }

    private SalPaymentPlan requirePlanForUpdate(Long id) {
        SalPaymentPlan plan = planMapper.selectOne(Wrappers.<SalPaymentPlan>lambdaQuery()
                .eq(SalPaymentPlan::getId, id).last("FOR UPDATE"));
        if (plan == null) {
            throw com.huagong.erp.common.exception.BizException.notFound("收款计划不存在");
        }
        return plan;
    }

    private SalPaymentPlan requirePlan(Long id) {
        SalPaymentPlan plan = planMapper.selectById(id);
        if (plan == null) {
            throw BizException.notFound("收款计划不存在");
        }
        return plan;
    }

    private SalContract requireVisibleContract(Long contractId) {
        var wrapper = Wrappers.<SalContract>lambdaQuery().eq(SalContract::getId, contractId);
        dataScopeService.apply(wrapper, SalContract::getDeptId, SalContract::getOwnerId);
        SalContract contract = contractMapper.selectOne(wrapper);
        if (contract == null) {
            throw BizException.notFound("合同不存在或无权访问");
        }
        return contract;
    }

    private PaymentPlanView toView(SalPaymentPlan plan) {
        return new PaymentPlanView(
                plan.getId(),
                plan.getContractId(),
                plan.getSeq(),
                plan.getPlanDate(),
                plan.getRatio(),
                plan.getAmount(),
                plan.getReceivedAmount(),
                effectiveStatus(plan),
                plan.getRemark(),
                plan.getCreatedAt());
    }

    private String effectiveStatus(SalPaymentPlan plan) {
        if (PAID.equals(plan.getStatus())) {
            return PAID;
        }
        if (plan.getPlanDate() != null && plan.getPlanDate().isBefore(LocalDate.now())) {
            return OVERDUE;
        }
        if (plan.getReceivedAmount() != null && plan.getReceivedAmount().compareTo(ZERO) > 0) {
            return PARTIAL;
        }
        return PENDING;
    }
}
