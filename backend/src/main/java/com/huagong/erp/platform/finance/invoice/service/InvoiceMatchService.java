package com.huagong.erp.platform.finance.invoice.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceMatchView;
import com.huagong.erp.platform.finance.invoice.entity.FinInvoice;
import com.huagong.erp.platform.finance.invoice.entity.FinInvoiceReceipt;
import com.huagong.erp.platform.finance.invoice.mapper.FinInvoiceMapper;
import com.huagong.erp.platform.finance.invoice.mapper.FinInvoiceReceiptMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.sales.payment.entity.SalReceiptRecord;
import com.huagong.erp.platform.sales.payment.mapper.SalReceiptRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Allocates sales receipts to a specific invoice. Amounts are normalized to
 * base currency so foreign-currency contracts and invoices reconcile cleanly.
 */
@Service
@RequiredArgsConstructor
public class InvoiceMatchService {

    private static final BigDecimal ZERO = new BigDecimal("0.0000");

    private final FinInvoiceMapper invoiceMapper;
    private final FinInvoiceReceiptMapper matchMapper;
    private final SalReceiptRecordMapper receiptMapper;
    private final SalContractMapper contractMapper;

    public InvoiceMatchView view(Long invoiceId) {
        FinInvoice invoice = requireSalesInvoice(invoiceId, false);
        return buildView(invoice);
    }

    @Transactional
    public InvoiceMatchView autoMatch(Long invoiceId) {
        FinInvoice invoice = requireSalesInvoice(invoiceId, true);
        if (invoice.getContractId() == null) {
            throw BizException.badRequest("发票未关联合同，无法按合同收款核销");
        }
        SalContract contract = contractMapper.selectById(invoice.getContractId());
        if (contract == null) {
            throw BizException.notFound("合同不存在");
        }
        BigDecimal rate = contract.getExchangeRate() == null ? BigDecimal.ONE : contract.getExchangeRate();
        BigDecimal invoiceBase = baseAmount(invoice);
        BigDecimal alreadyMatched = matchesForInvoice(invoiceId).stream()
                .map(FinInvoiceReceipt::getBaseAmount)
                .reduce(ZERO, BigDecimal::add);
        BigDecimal remaining = invoiceBase.subtract(alreadyMatched);
        if (remaining.signum() <= 0) {
            return buildView(invoice);
        }

        List<SalReceiptRecord> receipts = receiptMapper.selectList(
                Wrappers.<SalReceiptRecord>lambdaQuery()
                        .eq(SalReceiptRecord::getContractId, invoice.getContractId())
                        .orderByAsc(SalReceiptRecord::getReceiveDate)
                        .orderByAsc(SalReceiptRecord::getId));
        if (receipts.isEmpty()) {
            return buildView(invoice);
        }
        List<Long> receiptIds = receipts.stream().map(SalReceiptRecord::getId).toList();
        Map<Long, BigDecimal> allocatedByReceipt = new HashMap<>();
        for (FinInvoiceReceipt match : matchMapper.selectList(Wrappers.<FinInvoiceReceipt>lambdaQuery()
                .in(FinInvoiceReceipt::getReceiptId, receiptIds))) {
            allocatedByReceipt.merge(match.getReceiptId(), match.getBaseAmount(), BigDecimal::add);
        }

        for (SalReceiptRecord receipt : receipts) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal receiptBase = nz(receipt.getAmount()).multiply(rate).setScale(4, RoundingMode.HALF_UP);
            BigDecimal available = receiptBase.subtract(allocatedByReceipt.getOrDefault(receipt.getId(), ZERO));
            if (available.signum() <= 0) {
                continue;
            }
            BigDecimal amount = available.min(remaining).setScale(4, RoundingMode.HALF_UP);
            FinInvoiceReceipt match = new FinInvoiceReceipt();
            match.setInvoiceId(invoiceId);
            match.setReceiptId(receipt.getId());
            match.setBaseAmount(amount);
            matchMapper.insert(match);
            remaining = remaining.subtract(amount);
        }
        return buildView(invoice);
    }

    /**
     * Manually allocate one receipt to the invoice. Amount is in base currency.
     */
    @Transactional
    public InvoiceMatchView manualMatch(Long invoiceId, Long receiptId, BigDecimal amount) {
        FinInvoice invoice = requireSalesInvoice(invoiceId, true);
        if (invoice.getContractId() == null) {
            throw BizException.badRequest("发票未关联合同，无法核销收款");
        }
        SalReceiptRecord receipt = receiptMapper.selectById(receiptId);
        if (receipt == null) {
            throw BizException.notFound("收款记录不存在");
        }
        if (!invoice.getContractId().equals(receipt.getContractId())) {
            throw BizException.badRequest("收款记录不属于该发票的合同");
        }
        SalContract contract = contractMapper.selectById(invoice.getContractId());
        BigDecimal rate = contract == null || contract.getExchangeRate() == null
                ? BigDecimal.ONE : contract.getExchangeRate();
        BigDecimal receiptBase = nz(receipt.getAmount()).multiply(rate)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal allocated = matchMapper.selectList(Wrappers.<FinInvoiceReceipt>lambdaQuery()
                        .eq(FinInvoiceReceipt::getReceiptId, receiptId)).stream()
                .map(FinInvoiceReceipt::getBaseAmount)
                .reduce(ZERO, BigDecimal::add);
        if (amount.compareTo(receiptBase.subtract(allocated)) > 0) {
            throw BizException.badRequest("核销金额超过该收款可用金额");
        }
        BigDecimal matched = matchesForInvoice(invoiceId).stream()
                .map(FinInvoiceReceipt::getBaseAmount)
                .reduce(ZERO, BigDecimal::add);
        if (amount.compareTo(baseAmount(invoice).subtract(matched)) > 0) {
            throw BizException.badRequest("核销金额超过发票未核销金额");
        }
        FinInvoiceReceipt match = new FinInvoiceReceipt();
        match.setInvoiceId(invoiceId);
        match.setReceiptId(receiptId);
        match.setBaseAmount(amount.setScale(4, RoundingMode.HALF_UP));
        matchMapper.insert(match);
        return buildView(invoice);
    }

    public List<com.huagong.erp.platform.finance.invoice.dto.ReceiptOption> receiptOptions(Long invoiceId) {
        FinInvoice invoice = requireSalesInvoice(invoiceId, false);
        if (invoice.getContractId() == null) {
            return List.of();
        }
        SalContract contract = contractMapper.selectById(invoice.getContractId());
        BigDecimal rate = contract == null || contract.getExchangeRate() == null
                ? BigDecimal.ONE : contract.getExchangeRate();
        List<SalReceiptRecord> receipts = receiptMapper.selectList(
                Wrappers.<SalReceiptRecord>lambdaQuery()
                        .eq(SalReceiptRecord::getContractId, invoice.getContractId())
                        .orderByAsc(SalReceiptRecord::getReceiveDate)
                        .orderByAsc(SalReceiptRecord::getId));
        if (receipts.isEmpty()) {
            return List.of();
        }
        Map<Long, BigDecimal> allocatedByReceipt = new HashMap<>();
        for (FinInvoiceReceipt match : matchMapper.selectList(Wrappers.<FinInvoiceReceipt>lambdaQuery()
                .in(FinInvoiceReceipt::getReceiptId,
                        receipts.stream().map(SalReceiptRecord::getId).toList()))) {
            allocatedByReceipt.merge(match.getReceiptId(), match.getBaseAmount(), BigDecimal::add);
        }
        return receipts.stream().map(receipt -> {
            BigDecimal base = nz(receipt.getAmount()).multiply(rate)
                    .setScale(4, RoundingMode.HALF_UP);
            BigDecimal allocated = allocatedByReceipt.getOrDefault(receipt.getId(), ZERO);
            return new com.huagong.erp.platform.finance.invoice.dto.ReceiptOption(
                    receipt.getId(), receipt.getReceiveDate(), receipt.getAmount(),
                    allocated, base.subtract(allocated));
        }).toList();
    }

    @Transactional
    public void clear(Long invoiceId) {
        requireSalesInvoice(invoiceId, false);
        matchMapper.hardDeleteByInvoice(TenantContext.getOrDefault(), invoiceId);
    }

    private InvoiceMatchView buildView(FinInvoice invoice) {
        List<FinInvoiceReceipt> matches = matchesForInvoice(invoice.getId());
        BigDecimal matched = matches.stream()
                .map(FinInvoiceReceipt::getBaseAmount)
                .reduce(ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal invoiceBase = baseAmount(invoice);
        List<Long> receiptIds = matches.stream().map(FinInvoiceReceipt::getReceiptId).toList();
        Map<Long, SalReceiptRecord> receipts = receiptIds.isEmpty() ? Map.of()
                : receiptMapper.selectBatchIds(receiptIds).stream()
                        .collect(java.util.stream.Collectors.toMap(SalReceiptRecord::getId, item -> item));
        List<InvoiceMatchView.Allocation> allocations = new ArrayList<>();
        for (FinInvoiceReceipt match : matches) {
            SalReceiptRecord receipt = receipts.get(match.getReceiptId());
            allocations.add(new InvoiceMatchView.Allocation(match.getReceiptId(),
                    receipt == null ? null : receipt.getReceiveDate(), match.getBaseAmount()));
        }
        return new InvoiceMatchView(invoice.getId(), invoice.getInvoiceNo(), invoiceBase,
                matched, invoiceBase.subtract(matched).setScale(4, RoundingMode.HALF_UP), allocations);
    }

    private List<FinInvoiceReceipt> matchesForInvoice(Long invoiceId) {
        return matchMapper.selectList(Wrappers.<FinInvoiceReceipt>lambdaQuery()
                .eq(FinInvoiceReceipt::getInvoiceId, invoiceId)
                .orderByAsc(FinInvoiceReceipt::getId));
    }

    private FinInvoice requireSalesInvoice(Long invoiceId, boolean forUpdate) {
        var wrapper = Wrappers.<FinInvoice>lambdaQuery().eq(FinInvoice::getId, invoiceId);
        if (forUpdate) {
            wrapper.last("for update");
        }
        FinInvoice invoice = invoiceMapper.selectOne(wrapper);
        if (invoice == null) {
            throw BizException.notFound("发票不存在");
        }
        if (!InvoiceService.SALES.equals(invoice.getDirection())
                || !InvoiceService.NORMAL.equals(invoice.getStatus())) {
            throw BizException.badRequest("只有正常销售发票可以核销");
        }
        return invoice;
    }

    private static BigDecimal baseAmount(FinInvoice invoice) {
        if (invoice.getBaseTotalAmount() != null) {
            return invoice.getBaseTotalAmount().setScale(4, RoundingMode.HALF_UP);
        }
        return nz(invoice.getTotalAmount()).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
