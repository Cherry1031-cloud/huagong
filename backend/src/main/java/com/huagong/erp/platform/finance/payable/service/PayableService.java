package com.huagong.erp.platform.finance.payable.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.finance.payable.dto.PaymentResult;
import com.huagong.erp.platform.finance.payable.dto.PayableQuery;
import com.huagong.erp.platform.finance.payable.dto.PayableView;
import com.huagong.erp.platform.finance.payable.dto.PaymentRecordView;
import com.huagong.erp.platform.finance.payable.dto.PaymentRequest;
import com.huagong.erp.platform.finance.ledger.service.LedgerPostingService;
import com.huagong.erp.platform.finance.payable.entity.FinPayable;
import com.huagong.erp.platform.finance.payable.entity.FinPaymentRecord;
import com.huagong.erp.platform.finance.payable.mapper.FinPayableMapper;
import com.huagong.erp.platform.finance.payable.mapper.FinPaymentRecordMapper;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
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
public class PayableService {

    private final CompanyService companyService;

    public static final String UNPAID = "UNPAID";
    public static final String PARTIAL = "PARTIAL";
    public static final String PAID = "PAID";
    public static final String OVERDUE = "OVERDUE";

    private static final BigDecimal ZERO = new BigDecimal("0.0000");

    private final FinPayableMapper payableMapper;
    private final FinPaymentRecordMapper recordMapper;
    private final PurSupplierMapper supplierMapper;
    private final ApprovalService approvalService;
    private final LedgerPostingService ledgerPostingService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

    @Transactional
    public void addForReceipt(PurOrder order, BigDecimal receiptAmount) {
        if (receiptAmount == null || receiptAmount.signum() <= 0) {
            return;
        }
        FinPayable payable = payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getPurchaseOrderId, order.getId())
                .last("limit 1"));
        if (payable == null) {
            payable = new FinPayable();
            payable.setCompanyId(order.getCompanyId());
            payable.setPurchaseOrderId(order.getId());
            payable.setSourceType("PURCHASE");
            payable.setOrderCode(order.getCode());
            payable.setSupplierId(order.getSupplierId());
            payable.setTotalAmount(receiptAmount);
            payable.setCurrency("CNY");
            payable.setExchangeRate(BigDecimal.ONE);
            payable.setBaseTotalAmount(receiptAmount);
            payable.setPaidAmount(ZERO);
            payable.setBasePaidAmount(ZERO);
            LocalDate due = order.getExpectedDate();
            if (due == null) {
                LocalDate base = order.getOrderDate() == null ? LocalDate.now() : order.getOrderDate();
                due = base.plusDays(30);
            }
            payable.setDueDate(due);
            payable.setStatus(UNPAID);
            payable.setRemark("采购入库自动生成");
            payableMapper.insert(payable);
            return;
        }
        BigDecimal total = (payable.getTotalAmount() == null ? ZERO : payable.getTotalAmount()).add(receiptAmount);
        BigDecimal paid = payable.getPaidAmount() == null ? ZERO : payable.getPaidAmount();
        payable.setTotalAmount(total);
        payable.setStatus(paid.compareTo(total) >= 0 ? PAID
                : paid.signum() > 0 ? PARTIAL : UNPAID);
        payableMapper.updateById(payable);
    }

    /**
     * Expense reimbursement approved: create one unpaid AP row. Paying that row
     * marks the expense paid (full payment only).
     */
    @Transactional
    public void addForExpense(com.huagong.erp.platform.finance.expense.entity.FinExpense expense) {
        if (expense == null || expense.getTotalAmount() == null
                || expense.getTotalAmount().signum() <= 0) {
            return;
        }
        FinPayable payable = payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getExpenseId, expense.getId())
                .last("limit 1"));
        if (payable != null) {
            return;
        }
        payable = new FinPayable();
        payable.setCompanyId(expense.getCompanyId());
        payable.setExpenseId(expense.getId());
        payable.setSourceType("EXPENSE");
        payable.setOrderCode(expense.getCode());
        payable.setTotalAmount(expense.getTotalAmount());
        payable.setCurrency("CNY");
        payable.setExchangeRate(BigDecimal.ONE);
        payable.setBaseTotalAmount(expense.getTotalAmount());
        payable.setPaidAmount(ZERO);
        payable.setBasePaidAmount(ZERO);
        payable.setDueDate(LocalDate.now().plusDays(30));
        payable.setStatus(UNPAID);
        payable.setRemark("费用报销审批通过自动生成");
        payableMapper.insert(payable);
    }

    @Transactional
    public void addForPurchaseInvoice(com.huagong.erp.platform.finance.invoice.entity.FinInvoice invoice) {
        if (invoice == null || invoice.getTotalAmount() == null
                || invoice.getTotalAmount().signum() <= 0) {
            return;
        }
        FinPayable payable = payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getInvoiceId, invoice.getId())
                .last("limit 1"));
        if (payable != null) {
            return;
        }
        payable = new FinPayable();
        payable.setCompanyId(invoice.getCompanyId());
        payable.setInvoiceId(invoice.getId());
        payable.setPurchaseOrderId(invoice.getPurchaseOrderId());
        payable.setSourceType("PURCHASE_INVOICE");
        payable.setOrderCode(invoice.getInvoiceNo());
        payable.setSupplierId(invoice.getPartnerId());
        payable.setTotalAmount(invoice.getTotalAmount());
        payable.setCurrency(invoice.getCurrency() == null ? "CNY" : invoice.getCurrency());
        payable.setExchangeRate(invoice.getExchangeRate() == null
                ? BigDecimal.ONE : invoice.getExchangeRate());
        payable.setBaseTotalAmount(invoice.getBaseTotalAmount() == null
                ? invoice.getTotalAmount() : invoice.getBaseTotalAmount());
        payable.setPaidAmount(ZERO);
        payable.setBasePaidAmount(ZERO);
        payable.setDueDate((invoice.getInvoiceDate() == null
                ? LocalDate.now() : invoice.getInvoiceDate()).plusDays(30));
        payable.setStatus(UNPAID);
        payable.setRemark("采购发票自动生成");
        payableMapper.insert(payable);
    }

    public PageResult<PayableView> page(PayableQuery query) {
        var wrapper = Wrappers.<FinPayable>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinPayable::getOrderCode, keyword).or().like(FinPayable::getRemark, keyword));
        }
        if (query.getSupplierId() != null) {
            wrapper.eq(FinPayable::getSupplierId, query.getSupplierId());
        }
        LocalDate today = LocalDate.now();
        if (PAID.equals(query.getStatus())) {
            wrapper.eq(FinPayable::getStatus, PAID);
        } else if (OVERDUE.equals(query.getStatus())) {
            wrapper.ne(FinPayable::getStatus, PAID)
                    .isNotNull(FinPayable::getDueDate)
                    .lt(FinPayable::getDueDate, today);
        } else if (UNPAID.equals(query.getStatus()) || PARTIAL.equals(query.getStatus())) {
            wrapper.eq(FinPayable::getStatus, query.getStatus())
                    .and(w -> w.isNull(FinPayable::getDueDate).or().ge(FinPayable::getDueDate, today));
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(FinPayable::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(FinPayable::getCompanyId, allowed);
            }
        }
        wrapper.orderByAsc(FinPayable::getStatus).orderByAsc(FinPayable::getDueDate)
                .orderByDesc(FinPayable::getId);

        Page<FinPayable> page = payableMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<PaymentRecordView> payments(Long id) {
        require(id);
        return recordMapper.selectList(Wrappers.<FinPaymentRecord>lambdaQuery()
                        .eq(FinPaymentRecord::getPayableId, id)
                        .orderByDesc(FinPaymentRecord::getPayDate)
                        .orderByDesc(FinPaymentRecord::getId))
                .stream()
                .map(record -> new PaymentRecordView(record.getId(), record.getAmount(), record.getPayDate(),
                        record.getMethod(), record.getRemark(), record.getCreatedAt()))
                .toList();
    }

    @Transactional
    public PaymentResult pay(Long id, PaymentRequest request) {
        FinPayable payable = require(id);
        validatePayment(payable, request);
        String payload;
        try {
            payload = objectMapper.writeValueAsString(request);
        } catch (JacksonException e) {
            throw BizException.badRequest("付款参数序列化失败");
        }
        Long approvalId = approvalService.start("PAYABLE_PAYMENT", payable.getId(), payable.getOrderCode(),
                "付款审批：" + payable.getOrderCode(), request.amount(), payload);
        if (approvalId != null) {
            return new PaymentResult("PENDING_APPROVAL", approvalId);
        }
        executePay(payable, request);
        return new PaymentResult("PAID", null);
    }

    @EventListener
    public void onApprovalDecided(ApprovalDecidedEvent event) {
        if (!"PAYABLE_PAYMENT".equals(event.bizType()) || !event.approved()) {
            return;
        }
        FinPayable payable = payableMapper.selectById(event.bizId());
        if (payable == null) {
            throw BizException.notFound("应付账款不存在");
        }
        PaymentRequest request;
        try {
            request = objectMapper.readValue(event.payload(), PaymentRequest.class);
        } catch (JacksonException e) {
            throw BizException.badRequest("审批付款参数解析失败");
        }
        executePay(payable, request);
    }

    private void validatePayment(FinPayable payable, PaymentRequest request) {
        if (PAID.equals(payable.getStatus())) {
            throw BizException.conflict("该应付账款已付清");
        }
        BigDecimal total = payable.getTotalAmount() == null ? ZERO : payable.getTotalAmount();
        BigDecimal paid = payable.getPaidAmount() == null ? ZERO : payable.getPaidAmount();
        BigDecimal outstanding = total.subtract(paid);
        if (request.amount().compareTo(outstanding) > 0) {
            throw BizException.badRequest("付款金额超过未付金额");
        }
    }

    private void executePay(FinPayable payable, PaymentRequest request) {
        validatePayment(payable, request);
        BigDecimal total = payable.getTotalAmount() == null ? ZERO : payable.getTotalAmount();
        BigDecimal paid = payable.getPaidAmount() == null ? ZERO : payable.getPaidAmount();

        FinPaymentRecord record = new FinPaymentRecord();
        record.setPayableId(payable.getId());
        record.setAmount(request.amount());
        record.setPayDate(request.payDate() == null ? LocalDate.now() : request.payDate());
        record.setMethod(StringUtils.hasText(request.method()) ? request.method() : "BANK");
        record.setRemark(request.remark());
        BigDecimal payableRate = payable.getExchangeRate() == null
                ? BigDecimal.ONE : payable.getExchangeRate();
        BigDecimal paymentRate = request.exchangeRate() == null
                ? payableRate : request.exchangeRate();
        record.setCurrency(payable.getCurrency() == null ? "CNY" : payable.getCurrency());
        record.setExchangeRate(paymentRate);
        BigDecimal apAmount = request.amount().multiply(payableRate)
                .setScale(4, java.math.RoundingMode.HALF_UP);
        BigDecimal baseAmount = request.amount().multiply(paymentRate)
                .setScale(4, java.math.RoundingMode.HALF_UP);
        record.setApAmount(apAmount);
        record.setBaseAmount(baseAmount);
        record.setFxGainLoss(baseAmount.subtract(apAmount));
        recordMapper.insert(record);

        BigDecimal newPaid = paid.add(request.amount());
        BigDecimal paidBase = (payable.getBasePaidAmount() == null
                ? ZERO : payable.getBasePaidAmount()).add(record.getBaseAmount());
        payable.setBasePaidAmount(paidBase);
        payable.setPaidAmount(newPaid);
        payable.setStatus(newPaid.compareTo(total) >= 0 ? PAID : PARTIAL);
        payableMapper.updateById(payable);
        ledgerPostingService.postPurchasePayment(record, payable);
        if (payable.getExpenseId() != null && PAID.equals(payable.getStatus())) {
            jdbc.update("""
                    UPDATE fin_expense SET status = 'PAID', paid_at = NOW(3)
                     WHERE id = ? AND tenant_id = ? AND status = 'APPROVED'
                    """, payable.getExpenseId(),
                    com.huagong.erp.common.tenant.TenantContext.getOrDefault());
        }
    }

    private FinPayable require(Long id) {
        FinPayable payable = payableMapper.selectById(id);
        if (payable == null) {
            throw BizException.notFound("应付账款不存在");
        }
        return payable;
    }

    private List<PayableView> toViews(List<FinPayable> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> supplierIds = records.stream().map(FinPayable::getSupplierId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, PurSupplier> suppliers = supplierIds.isEmpty()
                ? Map.of()
                : supplierMapper.selectBatchIds(supplierIds).stream()
                        .collect(Collectors.toMap(PurSupplier::getId, supplier -> supplier));
        LocalDate today = LocalDate.now();
        return records.stream().map(payable -> {
            PurSupplier supplier = payable.getSupplierId() == null
                    ? null : suppliers.get(payable.getSupplierId());
            BigDecimal total = payable.getTotalAmount() == null ? ZERO : payable.getTotalAmount();
            BigDecimal paid = payable.getPaidAmount() == null ? ZERO : payable.getPaidAmount();
            String status;
            if (PAID.equals(payable.getStatus())) {
                status = PAID;
            } else if (payable.getDueDate() != null && payable.getDueDate().isBefore(today)) {
                status = OVERDUE;
            } else {
                status = payable.getStatus();
            }
            return new PayableView(payable.getId(), payable.getPurchaseOrderId(), payable.getOrderCode(),
                    payable.getSourceType(),
                    payable.getSupplierId(), supplier == null ? null : supplier.getName(),
                    total, payable.getCurrency(), payable.getExchangeRate(),
                    payable.getBaseTotalAmount(), payable.getBasePaidAmount(),
                    paid, total.subtract(paid), payable.getDueDate(), status,
                    payable.getRemark(), payable.getCreatedAt());
        }).toList();
    }
}
