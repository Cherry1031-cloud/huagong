package com.huagong.erp.platform.finance.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.finance.invoice.entity.FinInvoice;
import com.huagong.erp.platform.finance.ledger.dto.SystemVoucherLine;
import com.huagong.erp.platform.finance.ledger.dto.VoucherEntryRequest;
import com.huagong.erp.platform.finance.ledger.dto.VoucherEntryView;
import com.huagong.erp.platform.finance.ledger.dto.VoucherQuery;
import com.huagong.erp.platform.finance.ledger.dto.VoucherRequest;
import com.huagong.erp.platform.finance.ledger.dto.VoucherView;
import com.huagong.erp.platform.finance.ledger.entity.FinAccount;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucher;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucherEntry;
import com.huagong.erp.platform.finance.ledger.mapper.FinAccountMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherEntryMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherMapper;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import com.huagong.erp.platform.number.service.NumberRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VoucherService {

    private final CompanyService companyService;

    public static final String DRAFT = "DRAFT";
    public static final String POSTED = "POSTED";
    public static final String SOURCE_INVOICE = "INVOICE";
    public static final String SOURCE_INVOICE_VOID = "INVOICE_VOID";
    public static final String SOURCE_PROFIT_CLOSE = "PROFIT_CLOSE";

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    private static final String AR = "1122";
    private static final String AP = "2202";
    private static final String INVENTORY = "1405";
    private static final String TAX = "2221";
    private static final String REVENUE = "6001";
    private static final String PROFIT = "4103";

    private final FinVoucherMapper voucherMapper;
    private final FinVoucherEntryMapper entryMapper;
    private final FinAccountMapper accountMapper;
    private final AccountService accountService;
    private final NumberRuleService numberRuleService;
    private final PeriodService periodService;
    private final JdbcTemplate jdbc;

    public PageResult<VoucherView> page(VoucherQuery query) {
        var wrapper = Wrappers.<FinVoucher>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinVoucher::getCode, keyword)
                    .or().like(FinVoucher::getSourceNo, keyword)
                    .or().like(FinVoucher::getRemark, keyword));
        }
        if (StringUtils.hasText(query.getPeriod())) {
            wrapper.eq(FinVoucher::getPeriod, query.getPeriod());
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(FinVoucher::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getSourceType())) {
            wrapper.eq(FinVoucher::getSourceType, query.getSourceType());
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(FinVoucher::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(FinVoucher::getCompanyId, allowed);
            }
        }
        wrapper.orderByDesc(FinVoucher::getVoucherDate).orderByDesc(FinVoucher::getId);
        Page<FinVoucher> page = voucherMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(v -> toView(v, false)).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public VoucherView view(Long id) {
        return toView(requireVisible(id), true);
    }

    public boolean existsFor(String sourceType, Long sourceId) {
        return existsFor(sourceType, sourceId, null);
    }

    public boolean existsFor(String sourceType, Long sourceId, Long companyId) {
        Long count = voucherMapper.selectCount(Wrappers.<FinVoucher>lambdaQuery()
                .eq(FinVoucher::getSourceType, sourceType)
                .eq(FinVoucher::getSourceId, sourceId)
                .eq(companyId != null, FinVoucher::getCompanyId, companyId));
        return count != null && count > 0;
    }

    private static final java.util.Set<String> CASH_FLOW_SOURCES = java.util.Set.of(
            "MANUAL", "OPERATING", "INVESTING", "FINANCING");

    private static String cashFlowSource(String sourceType) {
        if (!StringUtils.hasText(sourceType)) {
            return null;
        }
        String value = sourceType.trim().toUpperCase();
        if (!CASH_FLOW_SOURCES.contains(value)) {
            throw BizException.badRequest("现金流类别不正确");
        }
        return value;
    }

    @Transactional
    public Long create(VoucherRequest request) {
        FinVoucher voucher = new FinVoucher();
        voucher.setCompanyId(companyService.resolveForCreate(request.companyId()));
        voucher.setCode(numberRuleService.next("VOUCHER"));
        voucher.setVoucherDate(request.voucherDate());
        voucher.setPeriod(YearMonth.from(request.voucherDate()).toString());
        voucher.setStatus(DRAFT);
        voucher.setRemark(request.remark());
        voucher.setSourceType(cashFlowSource(request.sourceType()));
        List<FinVoucherEntry> entries = buildEntries(request.entries());
        voucher.setTotalDebit(totalDebit(entries));
        voucher.setTotalCredit(totalCredit(entries));
        voucherMapper.insert(voucher);
        saveEntries(voucher.getId(), entries);
        return voucher.getId();
    }

    @Transactional
    public void update(Long id, VoucherRequest request) {
        FinVoucher voucher = requireVisible(id);
        if (!DRAFT.equals(voucher.getStatus())) {
            throw BizException.conflict("已过账凭证不能修改");
        }
        List<FinVoucherEntry> entries = buildEntries(request.entries());
        voucher.setVoucherDate(request.voucherDate());
        voucher.setPeriod(YearMonth.from(request.voucherDate()).toString());
        voucher.setRemark(request.remark());
        voucher.setSourceType(cashFlowSource(request.sourceType()));
        voucher.setTotalDebit(totalDebit(entries));
        voucher.setTotalCredit(totalCredit(entries));
        voucherMapper.updateById(voucher);
        entryMapper.delete(Wrappers.<FinVoucherEntry>lambdaQuery().eq(FinVoucherEntry::getVoucherId, id));
        saveEntries(id, entries);
    }

    @Transactional
    public void delete(Long id) {
        FinVoucher voucher = requireVisible(id);
        if (!DRAFT.equals(voucher.getStatus())) {
            throw BizException.conflict("已过账凭证不能删除");
        }
        voucherMapper.deleteById(id);
        entryMapper.delete(Wrappers.<FinVoucherEntry>lambdaQuery().eq(FinVoucherEntry::getVoucherId, id));
    }

    @Transactional
    public void post(Long id) {
        FinVoucher voucher = requireVisible(id);
        if (!DRAFT.equals(voucher.getStatus())) {
            throw BizException.conflict("凭证已过账");
        }
        List<FinVoucherEntry> entries = loadEntries(id);
        validateBalanced(entries);
        periodService.assertOpen(voucher.getVoucherDate());
        voucher.setStatus(POSTED);
        voucher.setPostedAt(LocalDateTime.now());
        voucherMapper.updateById(voucher);
    }

    /**
     * 发票登记后自动生成并过账凭证（口径 A：出库即确认收入/应收）：
     * 销售出库确认时已按出库金额记收入与应收；发票登记时，若关联合同已有确认出库，
     * 仅对“累计开票超出已确认出库”的差额部分补记收入与应收，避免重复确认；
     * 未关联出库（纯开票未发货）时仍全额记账，保证账实不断链。
     */
    @Transactional
    public void autoPostInvoice(FinInvoice invoice) {
        if (existsFor(SOURCE_INVOICE, invoice.getId())) {
            return;
        }
        BigDecimal excl = baseOr(invoice.getBaseAmountExclTax(), invoice.getAmountExclTax());
        BigDecimal tax = baseOr(invoice.getBaseTaxAmount(), invoice.getTaxAmount());
        BigDecimal total = baseOr(invoice.getBaseTotalAmount(), invoice.getTotalAmount());
        if ("SALES".equals(invoice.getDirection()) && total.signum() > 0) {
            BigDecimal toBook = salesInvoiceUnbookedAmount(invoice, total);
            if (toBook.signum() <= 0) {
                return;
            }
            if (toBook.compareTo(total) < 0) {
                BigDecimal scaleExcl = excl.multiply(toBook).divide(total, 4, RoundingMode.HALF_UP);
                excl = scaleExcl;
                tax = toBook.subtract(scaleExcl);
                total = toBook;
            }
        }
        List<Line> lines = new ArrayList<>();
        FinAccount ar = accountService.requireByCode(AR);
        FinAccount ap = accountService.requireByCode(AP);
        FinAccount inventory = accountService.requireByCode(INVENTORY);
        FinAccount taxAccount = accountService.requireByCode(TAX);
        FinAccount revenue = accountService.requireByCode(REVENUE);
        boolean red = total.signum() < 0;
        if ("SALES".equals(invoice.getDirection())) {
            lines.add(new Line(ar, "销售发票 " + invoice.getInvoiceNo(),
                    red ? ZERO : total, red ? total.abs() : ZERO));
            if (excl.signum() != 0) {
                lines.add(new Line(revenue, "销售发票 " + invoice.getInvoiceNo(),
                        red ? excl.abs() : ZERO, red ? ZERO : excl));
            }
            if (tax.signum() != 0) {
                lines.add(new Line(taxAccount, "销项税额 " + invoice.getInvoiceNo(),
                        red ? tax.abs() : ZERO, red ? ZERO : tax));
            }
        } else {
            if (excl.signum() != 0) {
                lines.add(new Line(inventory, "采购发票 " + invoice.getInvoiceNo(),
                        red ? ZERO : excl, red ? excl.abs() : ZERO));
            }
            if (tax.signum() != 0) {
                lines.add(new Line(taxAccount, "进项税额 " + invoice.getInvoiceNo(),
                        red ? ZERO : tax, red ? tax.abs() : ZERO));
            }
            lines.add(new Line(ap, "采购发票 " + invoice.getInvoiceNo(),
                    red ? total.abs() : ZERO, red ? ZERO : total));
        }
        createPosted(lines, invoice.getInvoiceDate() == null ? LocalDate.now() : invoice.getInvoiceDate(),
                SOURCE_INVOICE, invoice.getId(), invoice.getInvoiceNo(), "发票登记自动生成",
                invoice.getCompanyId());
    }

    /**
     * 计算关联合同下尚未通过出库确认收入、需要由本次发票补记的含税金额。
     */
    private BigDecimal salesInvoiceUnbookedAmount(FinInvoice invoice, BigDecimal invoiceTotal) {
        Long contractId = invoice.getContractId();
        if (contractId == null) {
            return invoiceTotal;
        }
        BigDecimal deliveredTotal = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount), 0) FROM sal_delivery
                WHERE contract_id = ? AND status = 'CONFIRMED' AND deleted_at IS NULL
                """, BigDecimal.class, contractId);
        if (deliveredTotal == null || deliveredTotal.signum() <= 0) {
            return invoiceTotal;
        }
        BigDecimal otherInvoiced = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount), 0) FROM fin_invoice
                WHERE contract_id = ? AND direction = 'SALES' AND status <> 'VOID'
                  AND deleted_at IS NULL AND id <> ?
                """, BigDecimal.class, contractId, invoice.getId());
        BigDecimal covered = deliveredTotal.subtract(otherInvoiced == null ? ZERO : otherInvoiced)
                .max(ZERO).min(invoiceTotal);
        return invoiceTotal.subtract(covered).max(ZERO);
    }

    /**
     * 发票作废生成红字冲销凭证。
     */
    @Transactional
    public void reverseInvoice(FinInvoice invoice) {
        if (existsFor(SOURCE_INVOICE_VOID, invoice.getId())) {
            return;
        }
        FinVoucher original = voucherMapper.selectOne(Wrappers.<FinVoucher>lambdaQuery()
                .eq(FinVoucher::getSourceType, SOURCE_INVOICE)
                .eq(FinVoucher::getSourceId, invoice.getId())
                .last("limit 1"));
        if (original == null) {
            return;
        }
        List<Line> lines = loadEntries(original.getId()).stream()
                .map(entry -> new Line(accountService.requireByCode(entry.getAccountCode()),
                        "作废红冲 " + invoice.getInvoiceNo(), nz(entry.getCredit()), nz(entry.getDebit())))
                .toList();
        createPosted(lines, original.getVoucherDate(), SOURCE_INVOICE_VOID, invoice.getId(),
                invoice.getInvoiceNo(), "发票作废红冲", invoice.getCompanyId());
    }

    /**
     * 业务自动凭证：按科目编码生成并过账；同一来源只生成一次。
     */
    @Transactional
    public Long postSystemVoucher(LocalDate date, String sourceType, Long sourceId, String sourceNo,
                                  String remark, List<SystemVoucherLine> lines) {
        return postSystemVoucher(date, sourceType, sourceId, sourceNo, remark, lines, null);
    }

    @Transactional
    public Long postSystemVoucher(LocalDate date, String sourceType, Long sourceId, String sourceNo,
                                  String remark, List<SystemVoucherLine> lines, Long companyId) {
        if (existsFor(sourceType, sourceId, companyId)) {
            return null;
        }
        List<Line> entries = new ArrayList<>();
        for (SystemVoucherLine line : lines) {
            BigDecimal debit = scale(line.debit());
            BigDecimal credit = scale(line.credit());
            if (debit.signum() == 0 && credit.signum() == 0) {
                continue;
            }
            entries.add(new Line(accountService.requireByCode(line.accountCode()),
                    line.summary(), debit, credit));
        }
        if (entries.isEmpty()) {
            return null;
        }
        return createPosted(entries, date, sourceType, sourceId, sourceNo, remark, companyId);
    }

    /**
     * 期末损益结转：收入/费用科目余额转入本年利润，生成并过账结转凭证。
     */
    @Transactional
    public Long closeProfit(String period) {
        YearMonth month;
        try {
            month = YearMonth.parse(period);
        } catch (DateTimeParseException e) {
            throw BizException.badRequest("期间格式应为 YYYY-MM");
        }
        Long sourceId = Long.parseLong(period.replace("-", ""));
        Long companyId = CompanyContext.get() == null
                ? companyService.resolveForCreate() : CompanyContext.get();
        if (existsFor(SOURCE_PROFIT_CLOSE, sourceId, companyId)) {
            throw BizException.conflict("该公司该期间已做损益结转");
        }
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        List<FinVoucher> vouchers = voucherMapper.selectList(Wrappers.<FinVoucher>lambdaQuery()
                .eq(FinVoucher::getStatus, POSTED)
                .eq(FinVoucher::getCompanyId, companyId)
                .ge(FinVoucher::getVoucherDate, start)
                .le(FinVoucher::getVoucherDate, end));
        if (vouchers.isEmpty()) {
            throw BizException.conflict("该期间没有已过账凭证");
        }
        List<Long> voucherIds = vouchers.stream().map(FinVoucher::getId).toList();
        List<FinVoucherEntry> entries = entryMapper.selectList(Wrappers.<FinVoucherEntry>lambdaQuery()
                .in(FinVoucherEntry::getVoucherId, voucherIds));
        Map<Long, BigDecimal[]> balances = new HashMap<>();
        for (FinVoucherEntry entry : entries) {
            BigDecimal[] amounts = balances.computeIfAbsent(entry.getAccountId(),
                    id -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            amounts[0] = amounts[0].add(nz(entry.getDebit()));
            amounts[1] = amounts[1].add(nz(entry.getCredit()));
        }
        Map<Long, FinAccount> accounts = new HashMap<>();
        if (!balances.isEmpty()) {
            accountMapper.selectBatchIds(balances.keySet()).forEach(a -> accounts.put(a.getId(), a));
        }
        FinAccount profitAccount = accountService.requireByCode(PROFIT);
        List<Line> lines = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal[]> entry : balances.entrySet()) {
            FinAccount account = accounts.get(entry.getKey());
            if (account == null) {
                continue;
            }
            BigDecimal debit = entry.getValue()[0];
            BigDecimal credit = entry.getValue()[1];
            if ("INCOME".equals(account.getCategory())) {
                BigDecimal amount = credit.subtract(debit);
                if (amount.signum() > 0) {
                    lines.add(new Line(account, "结转本期收入", amount, ZERO));
                    lines.add(new Line(profitAccount, "结转本期收入", ZERO, amount));
                }
            } else if ("EXPENSE".equals(account.getCategory())) {
                BigDecimal amount = debit.subtract(credit);
                if (amount.signum() > 0) {
                    lines.add(new Line(profitAccount, "结转本期费用", amount, ZERO));
                    lines.add(new Line(account, "结转本期费用", ZERO, amount));
                }
            }
        }
        if (lines.isEmpty()) {
            throw BizException.conflict("该期间没有可结转的损益发生额");
        }
        return createPosted(lines, end, SOURCE_PROFIT_CLOSE, sourceId, period, "期末损益结转 " + period, companyId);
    }

    private Long createPosted(List<Line> lines, LocalDate date, String sourceType, Long sourceId,
                              String sourceNo, String remark) {
        return createPosted(lines, date, sourceType, sourceId, sourceNo, remark, null);
    }

    private Long createPosted(List<Line> lines, LocalDate date, String sourceType, Long sourceId,
                              String sourceNo, String remark, Long companyId) {
        List<FinVoucherEntry> entries = new ArrayList<>();
        int lineNo = 1;
        for (Line line : lines) {
            FinVoucherEntry entry = new FinVoucherEntry();
            entry.setLineNo(lineNo++);
            entry.setAccountId(line.account().getId());
            entry.setAccountCode(line.account().getCode());
            entry.setAccountName(line.account().getName());
            entry.setSummary(line.summary());
            entry.setDebit(scale(line.debit()));
            entry.setCredit(scale(line.credit()));
            entries.add(entry);
        }
        validateBalanced(entries);
        periodService.assertOpen(date);
        FinVoucher voucher = new FinVoucher();
        voucher.setCode(numberRuleService.next("VOUCHER"));
        voucher.setCompanyId(companyId != null ? companyId
                : CompanyContext.get() == null
                ? companyService.resolveForCreate() : CompanyContext.get());
        voucher.setVoucherDate(date);
        voucher.setPeriod(YearMonth.from(date).toString());
        voucher.setStatus(POSTED);
        voucher.setSourceType(sourceType);
        voucher.setSourceId(sourceId);
        voucher.setSourceNo(sourceNo);
        voucher.setTotalDebit(totalDebit(entries));
        voucher.setTotalCredit(totalCredit(entries));
        voucher.setRemark(remark);
        voucher.setPostedAt(LocalDateTime.now());
        voucherMapper.insert(voucher);
        saveEntries(voucher.getId(), entries);
        return voucher.getId();
    }

    private List<FinVoucherEntry> buildEntries(List<VoucherEntryRequest> requests) {
        List<FinVoucherEntry> entries = new ArrayList<>();
        int lineNo = 1;
        for (VoucherEntryRequest request : requests) {
            FinAccount account = accountMapper.selectById(request.accountId());
            if (account == null) {
                throw BizException.badRequest("会计科目不存在");
            }
            BigDecimal debit = scale(request.debit());
            BigDecimal credit = scale(request.credit());
            if (debit.signum() < 0 || credit.signum() < 0) {
                throw BizException.badRequest("借贷金额不能为负");
            }
            if (debit.signum() == 0 && credit.signum() == 0) {
                throw BizException.badRequest("分录借贷金额不能同时为 0");
            }
            if (debit.signum() > 0 && credit.signum() > 0) {
                throw BizException.badRequest("同一分录不能同时有借和贷");
            }
            FinVoucherEntry entry = new FinVoucherEntry();
            entry.setLineNo(lineNo++);
            entry.setAccountId(account.getId());
            entry.setAccountCode(account.getCode());
            entry.setAccountName(account.getName());
            entry.setSummary(StringUtils.hasText(request.summary()) ? request.summary() : "手工凭证");
            entry.setDebit(debit);
            entry.setCredit(credit);
            entries.add(entry);
        }
        validateBalanced(entries);
        return entries;
    }

    private void validateBalanced(List<FinVoucherEntry> entries) {
        if (entries.size() < 2) {
            throw BizException.badRequest("凭证至少需要两条分录");
        }
        BigDecimal debit = totalDebit(entries);
        BigDecimal credit = totalCredit(entries);
        if (debit.signum() <= 0 || debit.compareTo(credit) != 0) {
            throw BizException.badRequest("借贷不平衡：借方 " + debit.stripTrailingZeros().toPlainString()
                    + "，贷方 " + credit.stripTrailingZeros().toPlainString());
        }
    }

    private BigDecimal totalDebit(List<FinVoucherEntry> entries) {
        return entries.stream().map(e -> nz(e.getDebit())).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal totalCredit(List<FinVoucherEntry> entries) {
        return entries.stream().map(e -> nz(e.getCredit())).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
    }

    private void saveEntries(Long voucherId, List<FinVoucherEntry> entries) {
        for (FinVoucherEntry entry : entries) {
            entry.setVoucherId(voucherId);
            entryMapper.insert(entry);
        }
    }

    private List<FinVoucherEntry> loadEntries(Long voucherId) {
        return entryMapper.selectList(Wrappers.<FinVoucherEntry>lambdaQuery()
                .eq(FinVoucherEntry::getVoucherId, voucherId)
                .orderByAsc(FinVoucherEntry::getLineNo));
    }

    private FinVoucher requireVisible(Long id) {
        FinVoucher voucher = require(id);
        companyService.assertAccess(voucher.getCompanyId());
        return voucher;
    }

    private FinVoucher require(Long id) {
        FinVoucher voucher = voucherMapper.selectById(id);
        if (voucher == null) {
            throw BizException.notFound("记账凭证不存在");
        }
        return voucher;
    }

    private VoucherView toView(FinVoucher voucher, boolean includeEntries) {
        List<VoucherEntryView> entries = includeEntries
                ? loadEntries(voucher.getId()).stream().map(e -> new VoucherEntryView(e.getId(),
                        e.getLineNo(), e.getAccountId(), e.getAccountCode(), e.getAccountName(),
                        e.getSummary(), e.getDebit(), e.getCredit())).toList()
                : List.of();
        return new VoucherView(voucher.getId(), voucher.getCode(), voucher.getVoucherDate(),
                voucher.getPeriod(), voucher.getStatus(), voucher.getSourceType(), voucher.getSourceNo(),
                voucher.getTotalDebit(), voucher.getTotalCredit(), voucher.getRemark(),
                voucher.getPostedAt(), voucher.getCreatedAt(), entries);
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal baseOr(BigDecimal base, BigDecimal original) {
        return base != null && base.signum() > 0 ? scale(base) : scale(original);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private record Line(FinAccount account, String summary, BigDecimal debit, BigDecimal credit) {
    }
}
