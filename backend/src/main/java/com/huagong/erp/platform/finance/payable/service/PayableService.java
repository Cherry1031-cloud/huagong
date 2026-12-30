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
    public static final String PURCHASE_RECEIPT = "PURCHASE_RECEIPT";

    private static final BigDecimal ZERO = new BigDecimal("0.0000");

    private final FinPayableMapper payableMapper;
    private final FinPaymentRecordMapper recordMapper;
    private final PurSupplierMapper supplierMapper;
    private final com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper orderMapper;
    private final ApprovalService approvalService;
    private final LedgerPostingService ledgerPostingService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;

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
        ledgerPostingService.postExpenseAccrual(expense);
    }

    /**
     * Accrues a provisional payable when goods are received without an invoice.
     * One row per purchase order; later receipts increase the same row.
     */
    @Transactional
    public void addForReceipt(PurOrder order, BigDecimal receiptAmount) {
        if (order == null || receiptAmount == null || receiptAmount.signum() <= 0) {
            return;
        }
        FinPayable provisional = provisionalForOrder(order.getId());
        if (provisional == null) {
            Long invoiced = payableMapper.selectCount(Wrappers.<FinPayable>lambdaQuery()
                    .eq(FinPayable::getPurchaseOrderId, order.getId())
                    .isNotNull(FinPayable::getInvoiceId));
            if (invoiced != null && invoiced > 0) {
                // Invoices already carry this order's AP.
                return;
            }
            provisional = new FinPayable();
            provisional.setCompanyId(order.getCompanyId());
            provisional.setPurchaseOrderId(order.getId());
            provisional.setSourceType(PURCHASE_RECEIPT);
            provisional.setOrderCode(order.getCode());
            provisional.setSupplierId(order.getSupplierId());
            provisional.setCurrency("CNY");
            provisional.setExchangeRate(BigDecimal.ONE);
            provisional.setPaidAmount(ZERO);
            provisional.setBasePaidAmount(ZERO);
            provisional.setDueDate(LocalDate.now().plusDays(30));
            provisional.setStatus(UNPAID);
            provisional.setRemark("采购入库暂估应付");
            provisional.setTotalAmount(receiptAmount);
            provisional.setBaseTotalAmount(receiptAmount);
            payableMapper.insert(provisional);
            return;
        }
        BigDecimal total = nz(provisional.getTotalAmount()).add(receiptAmount);
        provisional.setTotalAmount(total);
        provisional.setBaseTotalAmount(total);
        provisional.setStatus(statusFor(nz(provisional.getPaidAmount()), total));
        payableMapper.updateById(provisional);
    }

    private FinPayable provisionalForOrder(Long orderId) {
        if (orderId == null) {
            return null;
        }
        return payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getPurchaseOrderId, orderId)
                .eq(FinPayable::getSourceType, PURCHASE_RECEIPT)
                .last("limit 1"));
    }

    /**
     * Reduces the provisional payable by the amount now covered by an invoice,
     * so received-but-uninvoiced goods stay on the AP subledger without
     * double-counting the invoice.
     */
    private void consumeProvisional(com.huagong.erp.platform.finance.invoice.entity.FinInvoice invoice) {
        FinPayable provisional = provisionalForOrder(invoice.getPurchaseOrderId());
        if (provisional == null) {
            return;
        }
        provisional.setPaidAmount(ZERO);
        provisional.setBasePaidAmount(ZERO);
        BigDecimal invoiceBase = invoice.getBaseTotalAmount() == null
                || invoice.getBaseTotalAmount().signum() <= 0
                ? nz(invoice.getTotalAmount())
                : invoice.getBaseTotalAmount();
        BigDecimal remaining = nz(provisional.getBaseTotalAmount()).subtract(invoiceBase);
        if (remaining.signum() <= 0) {
            payableMapper.deleteById(provisional.getId());
            return;
        }
        provisional.setTotalAmount(remaining);
        provisional.setBaseTotalAmount(remaining);
        provisional.setStatus(UNPAID);
        payableMapper.updateById(provisional);
    }

    /** Reduces the payable generated by an invoice (red invoice or reversal). */
    @Transactional
    public void reduceForInvoiceRed(com.huagong.erp.platform.finance.invoice.entity.FinInvoice invoice,
                                    BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        FinPayable payable = invoicePayable(invoice.getId());
        if (payable == null) {
            return;
        }
        BigDecimal total = nz(payable.getTotalAmount());
        BigDecimal paid = nz(payable.getPaidAmount());
        BigDecimal newTotal = total.subtract(amount);
        if (newTotal.compareTo(paid) < 0) {
            throw BizException.conflict("发票已付款，红冲金额超过未付金额");
        }
        payable.setTotalAmount(newTotal);
        payable.setStatus(statusFor(paid, newTotal));
        payableMapper.updateById(payable);
    }

    /** Restores the payable when a red invoice is voided. */
    @Transactional
    public void restoreForRedVoid(Long originalInvoiceId, BigDecimal amount) {
        if (originalInvoiceId == null || amount == null || amount.signum() <= 0) {
            return;
        }
        FinPayable payable = invoicePayable(originalInvoiceId);
        if (payable == null) {
            return;
        }
        BigDecimal total = nz(payable.getTotalAmount()).add(amount);
        payable.setTotalAmount(total);
        payable.setStatus(statusFor(nz(payable.getPaidAmount()), total));
        payableMapper.updateById(payable);
    }

    /** Voids an invoice payable; refuses when it already has payments. */
    @Transactional
    public void removeForInvoiceVoid(com.huagong.erp.platform.finance.invoice.entity.FinInvoice invoice) {
        FinPayable payable = invoicePayable(invoice.getId());
        if (payable == null) {
            return;
        }
        if (nz(payable.getPaidAmount()).signum() > 0) {
            throw BizException.conflict("发票已付款，不能作废");
        }
        payableMapper.deleteById(payable.getId());
    }

    private FinPayable invoicePayable(Long invoiceId) {
        return payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getInvoiceId, invoiceId)
                .last("limit 1"));
    }

    private static String statusFor(BigDecimal paid, BigDecimal total) {
        return paid.compareTo(total) >= 0 ? PAID : paid.signum() > 0 ? PARTIAL : UNPAID;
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
        FinPayable provisional = provisionalForOrder(invoice.getPurchaseOrderId());
        BigDecimal carriedPaid = ZERO;
        BigDecimal carriedBasePaid = ZERO;
        if (provisional != null) {
            carriedPaid = nz(provisional.getPaidAmount());
            carriedBasePaid = nz(provisional.getBasePaidAmount());
            BigDecimal invoiceBase = invoice.getBaseTotalAmount() == null
                    || invoice.getBaseTotalAmount().signum() <= 0
                    ? nz(invoice.getTotalAmount()) : invoice.getBaseTotalAmount();
            if (carriedPaid.signum() > 0
                    && invoiceBase.compareTo(nz(provisional.getBaseTotalAmount())) < 0) {
                throw BizException.conflict("暂估应付已付款，发票金额小于已入库金额，请按已入库金额开票");
            }
            if (carriedPaid.signum() > 0 && invoice.getCurrency() != null
                    && !"CNY".equalsIgnoreCase(invoice.getCurrency())) {
                throw BizException.conflict("暂估付款结转仅支持人民币发票");
            }
        }
        payable = new FinPayable();
        payable.setCompanyId(invoice.getCompanyId());
        payable.setInvoiceId(invoice.getId());
        payable.setPurchaseOrderId(invoice.getPurchaseOrderId());
        payable.setSourceType("PURCHASE_INVOICE");
        String orderCode = invoice.getInvoiceNo();
        if (invoice.getPurchaseOrderId() != null) {
            var order = orderMapper.selectById(invoice.getPurchaseOrderId());
            if (order != null) {
                orderCode = order.getCode();
            }
        }
        payable.setOrderCode(orderCode);
        payable.setSupplierId(invoice.getPartnerId());
        payable.setTotalAmount(invoice.getTotalAmount());
        payable.setCurrency(invoice.getCurrency() == null ? "CNY" : invoice.getCurrency());
        payable.setExchangeRate(invoice.getExchangeRate() == null
                ? BigDecimal.ONE : invoice.getExchangeRate());
        payable.setBaseTotalAmount(invoice.getBaseTotalAmount() == null
                ? invoice.getTotalAmount() : invoice.getBaseTotalAmount());
        BigDecimal paid = carriedPaid.min(nz(payable.getTotalAmount()));
        payable.setPaidAmount(paid);
        payable.setBasePaidAmount(carriedBasePaid);
        payable.setDueDate((invoice.getInvoiceDate() == null
                ? LocalDate.now() : invoice.getInvoiceDate()).plusDays(30));
        payable.setStatus(statusFor(paid, nz(payable.getTotalAmount())));
        payable.setRemark(carriedPaid.signum() > 0
                ? "采购发票自动生成，已承接暂估付款" : "采购发票自动生成");
        payableMapper.insert(payable);
        if (provisional != null && carriedPaid.signum() > 0) {
            recordMapper.update(null, Wrappers.<FinPaymentRecord>lambdaUpdate()
                    .eq(FinPaymentRecord::getPayableId, provisional.getId())
                    .set(FinPaymentRecord::getPayableId, payable.getId()));
        }
        consumeProvisional(invoice);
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
        requireVisible(id);
        return recordMapper.selectList(Wrappers.<FinPaymentRecord>lambdaQuery()
                        .eq(FinPaymentRecord::getPayableId, id)
                        .orderByDesc(FinPaymentRecord::getPayDate)
                        .orderByDesc(FinPaymentRecord::getId))
                .stream()
                .map(record -> new PaymentRecordView(record.getId(), record.getAmount(), record.getPayDate(),
                        record.getMethod(), record.getRemark(), record.getCreatedAt()))
                .toList();
    }

    /**
     * Pays an approved expense through its payable. Only the expense page may
     * trigger this; the generic payable payment endpoint rejects expense rows.
     */
    @Transactional
    public void payExpense(com.huagong.erp.platform.finance.expense.entity.FinExpense expense) {
        if (expense == null || expense.getId() == null) {
            throw BizException.badRequest("报销单不存在");
        }
        FinPayable payable = payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getExpenseId, expense.getId())
                .last("limit 1"));
        if (payable == null) {
            throw BizException.conflict("报销单尚未生成应付账款");
        }
        if (PAID.equals(payable.getStatus()) || nz(payable.getPaidAmount()).signum() > 0) {
            throw BizException.conflict("该报销单已付款");
        }
        BigDecimal amount = nz(payable.getTotalAmount());
        if (amount.signum() <= 0) {
            throw BizException.conflict("应付金额为 0，无需付款");
        }
        FinPaymentRecord record = new FinPaymentRecord();
        record.setPayableId(payable.getId());
        record.setAmount(amount);
        record.setPayDate(LocalDate.now());
        record.setMethod("BANK");
        record.setRemark("费用报销付款 " + expense.getCode());
        record.setCurrency(payable.getCurrency() == null ? "CNY" : payable.getCurrency());
        record.setExchangeRate(payable.getExchangeRate() == null
                ? BigDecimal.ONE : payable.getExchangeRate());
        record.setApAmount(amount);
        record.setBaseAmount(nz(payable.getBaseTotalAmount()));
        record.setFxGainLoss(ZERO);
        recordMapper.insert(record);

        payable.setPaidAmount(amount);
        payable.setBasePaidAmount(nz(payable.getBaseTotalAmount()));
        payable.setStatus(PAID);
        payableMapper.updateById(payable);
        ledgerPostingService.postExpensePayment(expense);
    }

    @Transactional
    public PaymentResult pay(Long id, PaymentRequest request) {
        // Lock the payable row so two concurrent submissions cannot both pass the
        // "no pending approval" check inside approvalService.start and create duplicates.
        FinPayable payable = requireVisibleForUpdate(id);
        if (payable.getExpenseId() != null) {
            throw BizException.conflict("费用报销请在报销单页面付款");
        }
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
        FinPayable updated = payableMapper.selectById(payable.getId());
        return new PaymentResult(updated != null && PAID.equals(updated.getStatus())
                ? "PAID" : "PARTIAL", null);
    }

    @EventListener
    @Transactional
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
        payable = payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getId, payable.getId()).last("FOR UPDATE"));
        if (payable == null) {
            throw BizException.notFound("应付账款不存在");
        }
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
        if (payableMapper.updateById(payable) == 0) {
            throw BizException.conflict("应付账款已被其他操作修改，请刷新后重试");
        }
        ledgerPostingService.postPurchasePayment(record, payable);
        if (payable.getExpenseId() != null && PAID.equals(payable.getStatus())) {
            jdbc.update("""
                    UPDATE fin_expense SET status = 'PAID', paid_at = NOW(3)
                     WHERE id = ? AND tenant_id = ? AND status = 'APPROVED'
                    """, payable.getExpenseId(),
                    com.huagong.erp.common.tenant.TenantContext.getOrDefault());
        }
    }

    private FinPayable requireVisible(Long id) {
        FinPayable payable = require(id);
        companyService.assertAccess(payable.getCompanyId());
        return payable;
    }

    private FinPayable requireVisibleForUpdate(Long id) {
        FinPayable payable = payableMapper.selectOne(Wrappers.<FinPayable>lambdaQuery()
                .eq(FinPayable::getId, id).last("FOR UPDATE"));
        if (payable == null) {
            throw BizException.notFound("应付账款不存在");
        }
        companyService.assertAccess(payable.getCompanyId());
        return payable;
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

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
