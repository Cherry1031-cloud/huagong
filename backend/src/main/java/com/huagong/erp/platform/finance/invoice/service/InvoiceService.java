package com.huagong.erp.platform.finance.invoice.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.crm.customer.entity.CrmCustomer;
import com.huagong.erp.platform.crm.customer.mapper.CrmCustomerMapper;
import com.huagong.erp.platform.finance.currency.service.CurrencyService;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceQuery;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceRequest;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceView;
import com.huagong.erp.platform.finance.invoice.entity.FinInvoice;
import com.huagong.erp.platform.finance.invoice.mapper.FinInvoiceMapper;
import com.huagong.erp.platform.finance.ledger.service.VoucherService;
import com.huagong.erp.platform.purchase.order.entity.PurOrder;
import com.huagong.erp.platform.purchase.order.mapper.PurOrderMapper;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.mapper.PurSupplierMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.contract.mapper.SalContractMapper;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final CompanyService companyService;
    private final com.huagong.erp.platform.auth.security.DataScopeService dataScopeService;
    private final com.huagong.erp.platform.finance.payable.service.PayableService payableService;

    public static final String SALES = "SALES";
    public static final String PURCHASE = "PURCHASE";
    public static final String NORMAL = "NORMAL";
    public static final String VOID = "VOID";

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE = BigDecimal.ONE;

    private final FinInvoiceMapper invoiceMapper;
    private final EmployeeDirectory employeeDirectory;
    private final CrmCustomerMapper customerMapper;
    private final PurSupplierMapper supplierMapper;
    private final SalContractMapper contractMapper;
    private final PurOrderMapper orderMapper;
    private final VoucherService voucherService;
    private final CurrencyService currencyService;

    public PageResult<InvoiceView> page(InvoiceQuery query) {
        var wrapper = Wrappers.<FinInvoice>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinInvoice::getInvoiceNo, keyword)
                    .or().like(FinInvoice::getInvoiceCode, keyword)
                    .or().like(FinInvoice::getPartnerName, keyword));
        }
        if (StringUtils.hasText(query.getDirection())) {
            wrapper.eq(FinInvoice::getDirection, query.getDirection());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(FinInvoice::getStatus, query.getStatus());
        }
        if (query.getEmployeeId() != null) {
            wrapper.eq(FinInvoice::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(FinInvoice::getEmployeeDeptId, query.getDeptId());
        }
        if (query.getPartnerId() != null) {
            wrapper.eq(FinInvoice::getPartnerId, query.getPartnerId());
        }
        if (query.getFrom() != null) {
            wrapper.ge(FinInvoice::getInvoiceDate, query.getFrom());
        }
        if (query.getTo() != null) {
            wrapper.le(FinInvoice::getInvoiceDate, query.getTo());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(FinInvoice::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(FinInvoice::getCompanyId, allowed);
            }
        }
        wrapper.orderByDesc(FinInvoice::getInvoiceDate).orderByDesc(FinInvoice::getId);
        Page<FinInvoice> page = invoiceMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public InvoiceView view(Long id) {
        return toViews(List.of(requireVisible(id))).get(0);
    }

    @Transactional
    public Long create(InvoiceRequest request) {
        validate(request, null);
        FinInvoice invoice = new FinInvoice();
        invoice.setCompanyId(companyService.resolveForCreate(request.companyId()));
        Long creatorId = CurrentUser.require().id();
        invoice.setCreatedBy(creatorId);
        employeeDirectory.fill(invoice, creatorId);
        apply(invoice, request);
        assertContractInvoicingLimit(invoice, null);
        invoice.setStatus(NORMAL);
        invoiceMapper.insert(invoice);
        voucherService.autoPostInvoice(invoice);
        if (PURCHASE.equals(invoice.getDirection())) {
            payableService.addForPurchaseInvoice(invoice);
        }
        return invoice.getId();
    }

    @Transactional
    public void update(Long id, InvoiceRequest request) {
        FinInvoice invoice = requireVisible(id);
        if (VOID.equals(invoice.getStatus())) {
            throw BizException.conflict("已作废发票不能修改");
        }
        if (voucherService.existsFor(VoucherService.SOURCE_INVOICE, id)) {
            throw BizException.conflict("发票已生成记账凭证，请作废后重新登记");
        }
        validate(request, id);
        apply(invoice, request);
        assertContractInvoicingLimit(invoice, id);
        invoiceMapper.updateById(invoice);
    }

    @Transactional
    public void delete(Long id) {
        requireVisible(id);
        if (voucherService.existsFor(VoucherService.SOURCE_INVOICE, id)) {
            throw BizException.conflict("发票已生成记账凭证，请作废后保留记录");
        }
        invoiceMapper.deleteById(id);
    }

    /**
     * Create a red (negative) invoice referencing the original. Amounts are
     * negated; the original invoice stays untouched.
     */
    @Transactional
    public Long redInvoice(Long id, String reason) {
        FinInvoice original = requireVisible(id);
        if (VOID.equals(original.getStatus())) {
            throw BizException.conflict("已作废发票不能再红冲");
        }
        Long existing = invoiceMapper.selectCount(Wrappers.<FinInvoice>lambdaQuery()
                .eq(FinInvoice::getRedOfId, id));
        if (existing != null && existing > 0) {
            throw BizException.conflict("该发票已红冲");
        }
        FinInvoice red = new FinInvoice();
        red.setCompanyId(original.getCompanyId());
        red.setDirection(original.getDirection());
        red.setInvoiceType("RED");
        red.setCurrency(original.getCurrency());
        red.setExchangeRate(original.getExchangeRate());
        red.setInvoiceCode(original.getInvoiceCode());
        String no = original.getInvoiceNo() + "-R";
        red.setInvoiceNo(no.length() > 50 ? no.substring(0, 50) : no);
        red.setPartnerId(original.getPartnerId());
        red.setPartnerName(original.getPartnerName());
        red.setInvoiceDate(LocalDate.now());
        red.setAmountExclTax(negate(original.getAmountExclTax()));
        red.setTaxRate(original.getTaxRate());
        red.setTaxAmount(negate(original.getTaxAmount()));
        red.setTotalAmount(negate(original.getTotalAmount()));
        red.setBaseAmountExclTax(negate(original.getBaseAmountExclTax()));
        red.setBaseTaxAmount(negate(original.getBaseTaxAmount()));
        red.setBaseTotalAmount(negate(original.getBaseTotalAmount()));
        red.setContractId(original.getContractId());
        red.setPurchaseOrderId(original.getPurchaseOrderId());
        red.setRedOfId(original.getId());
        red.setStatus(NORMAL);
        red.setRemark(StringUtils.hasText(reason) ? "红冲：" + reason : "红冲");
        invoiceMapper.insert(red);
        voucherService.autoPostInvoice(red);
        if (PURCHASE.equals(original.getDirection())) {
            payableService.reduceForInvoiceRed(original,
                    red.getTotalAmount() == null ? ZERO : red.getTotalAmount().abs());
        }
        return red.getId();
    }

    private BigDecimal negate(BigDecimal value) {
        return value == null ? null : value.negate();
    }

    @Transactional
    public void voidInvoice(Long id) {
        FinInvoice invoice = requireVisible(id);
        if (VOID.equals(invoice.getStatus())) {
            throw BizException.conflict("发票已作废");
        }
        if (invoice.getRedOfId() != null) {
            // Voiding a red invoice removes the reversal as well: restore AP.
            if (PURCHASE.equals(invoice.getDirection())) {
                payableService.restoreForRedVoid(invoice.getRedOfId(),
                        invoice.getTotalAmount() == null ? ZERO : invoice.getTotalAmount().abs());
            }
        } else {
            Long reds = invoiceMapper.selectCount(Wrappers.<FinInvoice>lambdaQuery()
                    .eq(FinInvoice::getRedOfId, id));
            if (reds != null && reds > 0) {
                throw BizException.conflict("该发票已红冲，不能再作废；请先作废红字发票");
            }
            if (PURCHASE.equals(invoice.getDirection())) {
                payableService.removeForInvoiceVoid(invoice);
            }
        }
        invoice.setStatus(VOID);
        invoiceMapper.updateById(invoice);
        voucherService.reverseInvoice(invoice);
    }

    private void validate(InvoiceRequest request, Long excludeId) {
        String direction = request.direction();
        if (!SALES.equals(direction) && !PURCHASE.equals(direction)) {
            throw BizException.badRequest("发票方向不合法");
        }
        Long duplicate = invoiceMapper.selectCount(Wrappers.<FinInvoice>lambdaQuery()
                .eq(FinInvoice::getDirection, direction)
                .eq(FinInvoice::getInvoiceNo, request.invoiceNo().trim())
                .ne(excludeId != null, FinInvoice::getId, excludeId));
        if (duplicate != null && duplicate > 0) {
            throw BizException.conflict("该发票号码已登记");
        }
        if (SALES.equals(direction)) {
            CrmCustomer customer = customerMapper.selectById(request.partnerId());
            if (customer == null) {
                throw BizException.badRequest("客户不存在");
            }
            if (request.contractId() != null) {
                SalContract contract = contractMapper.selectById(request.contractId());
                if (contract == null) {
                    throw BizException.badRequest("合同不存在");
                }
                if (!contract.getCustomerId().equals(request.partnerId())) {
                    throw BizException.badRequest("合同不属于该客户");
                }
            }
            if (request.purchaseOrderId() != null) {
                throw BizException.badRequest("销售发票不能关联采购订单");
            }
        } else {
            PurSupplier supplier = supplierMapper.selectById(request.partnerId());
            if (supplier == null) {
                throw BizException.badRequest("供应商不存在");
            }
            if (request.purchaseOrderId() != null) {
                PurOrder order = orderMapper.selectById(request.purchaseOrderId());
                if (order == null) {
                    throw BizException.badRequest("采购订单不存在");
                }
                if (!order.getSupplierId().equals(request.partnerId())) {
                    throw BizException.badRequest("采购订单不属于该供应商");
                }
            }
            if (request.contractId() != null) {
                throw BizException.badRequest("采购发票不能关联销售合同");
            }
        }
    }

    /**
     * Sales invoices linked to a contract must not exceed the contract amount.
     * Both sides are compared in base currency; voided invoices are ignored.
     */
    private void assertContractInvoicingLimit(FinInvoice invoice, Long excludeId) {
        BigDecimal newBase = invoice.getBaseTotalAmount() == null ? ZERO : invoice.getBaseTotalAmount();
        if (SALES.equals(invoice.getDirection()) && invoice.getContractId() != null) {
            SalContract contract = contractMapper.selectById(invoice.getContractId());
            if (contract == null) {
                return;
            }
            BigDecimal contractBase = contract.getBaseTotalAmount();
            if (contractBase == null) {
                BigDecimal rate = contract.getExchangeRate() == null ? ONE : contract.getExchangeRate();
                contractBase = (contract.getTotalAmount() == null ? ZERO : contract.getTotalAmount()).multiply(rate);
            }
            BigDecimal alreadyInvoiced = invoiceMapper.selectList(Wrappers.<FinInvoice>lambdaQuery()
                            .eq(FinInvoice::getContractId, invoice.getContractId())
                            .eq(FinInvoice::getDirection, SALES)
                            .eq(FinInvoice::getStatus, NORMAL)
                            .ne(excludeId != null, FinInvoice::getId, excludeId))
                    .stream()
                    .map(FinInvoice::getBaseTotalAmount)
                    .filter(Objects::nonNull)
                    .reduce(ZERO, BigDecimal::add);
            if (alreadyInvoiced.add(newBase).compareTo(contractBase.add(new BigDecimal("0.01"))) > 0) {
                throw BizException.conflict("累计开票金额超过合同金额，请核对合同或作废旧发票");
            }
            return;
        }

        if (PURCHASE.equals(invoice.getDirection()) && invoice.getPurchaseOrderId() != null) {
            PurOrder order = orderMapper.selectById(invoice.getPurchaseOrderId());
            if (order == null) {
                return;
            }
            BigDecimal orderAmount = order.getTotalAmount() == null ? ZERO : order.getTotalAmount();
            BigDecimal alreadyInvoiced = invoiceMapper.selectList(Wrappers.<FinInvoice>lambdaQuery()
                            .eq(FinInvoice::getPurchaseOrderId, invoice.getPurchaseOrderId())
                            .eq(FinInvoice::getDirection, PURCHASE)
                            .eq(FinInvoice::getStatus, NORMAL)
                            .ne(excludeId != null, FinInvoice::getId, excludeId))
                    .stream()
                    .map(FinInvoice::getBaseTotalAmount)
                    .filter(Objects::nonNull)
                    .reduce(ZERO, BigDecimal::add);
            if (alreadyInvoiced.add(newBase).compareTo(orderAmount.add(new BigDecimal("0.01"))) > 0) {
                throw BizException.conflict("累计开票金额超过采购订单金额，请核对订单或作废旧发票");
            }
        }
    }

    private void apply(FinInvoice invoice, InvoiceRequest request) {
        BigDecimal total = request.totalAmount();
        BigDecimal rate = request.taxRate() == null ? ZERO : request.taxRate();
        BigDecimal excl = total.divide(ONE.add(rate), 4, RoundingMode.HALF_UP);
        BigDecimal tax = total.subtract(excl);

        String currency = StringUtils.hasText(request.currency())
                ? request.currency().trim().toUpperCase() : CurrencyService.BASE_CURRENCY;
        BigDecimal masterRate = currencyService.requireRate(currency);
        BigDecimal exchangeRate = CurrencyService.BASE_CURRENCY.equals(currency)
                ? BigDecimal.ONE
                : (request.exchangeRate() == null ? masterRate : request.exchangeRate());
        if (exchangeRate.signum() <= 0) {
            throw BizException.badRequest("汇率必须大于 0");
        }

        invoice.setDirection(request.direction());
        invoice.setInvoiceType(StringUtils.hasText(request.invoiceType()) ? request.invoiceType() : "NORMAL");
        invoice.setCurrency(currency);
        invoice.setExchangeRate(exchangeRate);
        invoice.setInvoiceCode(request.invoiceCode());
        invoice.setInvoiceNo(request.invoiceNo().trim());
        invoice.setPartnerId(request.partnerId());
        invoice.setPartnerName(SALES.equals(request.direction())
                ? customerMapper.selectById(request.partnerId()).getName()
                : supplierMapper.selectById(request.partnerId()).getName());
        invoice.setInvoiceDate(request.invoiceDate());
        invoice.setAmountExclTax(excl);
        invoice.setTaxRate(rate);
        invoice.setTaxAmount(tax);
        invoice.setTotalAmount(total);
        invoice.setBaseAmountExclTax(excl.multiply(exchangeRate).setScale(4, RoundingMode.HALF_UP));
        invoice.setBaseTaxAmount(tax.multiply(exchangeRate).setScale(4, RoundingMode.HALF_UP));
        invoice.setBaseTotalAmount(total.multiply(exchangeRate).setScale(4, RoundingMode.HALF_UP));
        invoice.setContractId(request.contractId());
        invoice.setPurchaseOrderId(request.purchaseOrderId());
        invoice.setRemark(request.remark());
    }

    private FinInvoice requireVisible(Long id) {
        FinInvoice invoice = require(id);
        companyService.assertAccess(invoice.getCompanyId());
        dataScopeService.assertCanAccess(invoice.getEmployeeDeptId(), invoice.getCreatedBy());
        return invoice;
    }

    private FinInvoice require(Long id) {
        FinInvoice invoice = invoiceMapper.selectById(id);
        if (invoice == null) {
            throw BizException.notFound("发票不存在");
        }
        return invoice;
    }

    private List<InvoiceView> toViews(List<FinInvoice> invoices) {
        if (invoices.isEmpty()) {
            return List.of();
        }
        Set<Long> contractIds = invoices.stream().map(FinInvoice::getContractId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> contractCodes = contractIds.isEmpty() ? Map.of()
                : contractMapper.selectBatchIds(contractIds).stream()
                        .collect(Collectors.toMap(SalContract::getId, SalContract::getCode));
        Set<Long> orderIds = invoices.stream().map(FinInvoice::getPurchaseOrderId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> orderCodes = orderIds.isEmpty() ? Map.of()
                : orderMapper.selectBatchIds(orderIds).stream()
                        .collect(Collectors.toMap(PurOrder::getId, PurOrder::getCode));
        return invoices.stream().map(invoice -> new InvoiceView(invoice.getId(), invoice.getDirection(),
                invoice.getInvoiceType(), invoice.getCurrency(), invoice.getExchangeRate(),
                invoice.getInvoiceCode(), invoice.getInvoiceNo(),
                invoice.getPartnerId(), invoice.getPartnerName(), invoice.getInvoiceDate(),
                invoice.getAmountExclTax(), invoice.getTaxRate(), invoice.getTaxAmount(),
                invoice.getTotalAmount(), invoice.getBaseAmountExclTax(), invoice.getBaseTaxAmount(),
                invoice.getBaseTotalAmount(), invoice.getContractId(),
                invoice.getContractId() == null ? null : contractCodes.get(invoice.getContractId()),
                invoice.getPurchaseOrderId(),
                invoice.getPurchaseOrderId() == null ? null : orderCodes.get(invoice.getPurchaseOrderId()),
                invoice.getStatus(), invoice.getRemark(),
                invoice.getEmployeeName(), invoice.getEmployeeNo(), invoice.getCreatedAt())).toList();
    }
}
