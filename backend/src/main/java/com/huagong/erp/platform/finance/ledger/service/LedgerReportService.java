package com.huagong.erp.platform.finance.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.finance.ledger.dto.BalanceSheetView;
import com.huagong.erp.platform.finance.ledger.dto.FinancialReportRow;
import com.huagong.erp.platform.finance.ledger.dto.IncomeStatementView;
import com.huagong.erp.platform.finance.ledger.dto.TrialBalanceRow;
import com.huagong.erp.platform.finance.ledger.dto.TrialBalanceView;
import com.huagong.erp.platform.finance.ledger.entity.FinAccount;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucher;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucherEntry;
import com.huagong.erp.platform.finance.ledger.mapper.FinAccountMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherEntryMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherMapper;
import com.huagong.erp.platform.finance.opening.entity.FinOpeningBalance;
import com.huagong.erp.platform.finance.opening.mapper.FinOpeningBalanceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LedgerReportService {

    private final FinVoucherMapper voucherMapper;
    private final FinVoucherEntryMapper entryMapper;
    private final FinAccountMapper accountMapper;
    private final FinOpeningBalanceMapper openingBalanceMapper;

    public TrialBalanceView trialBalance(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        List<FinVoucher> vouchers = voucherMapper.selectList(Wrappers.<FinVoucher>lambdaQuery()
                .eq(FinVoucher::getStatus, VoucherService.POSTED)
                .ge(FinVoucher::getVoucherDate, start)
                .le(FinVoucher::getVoucherDate, end));
        if (vouchers.isEmpty()) {
            return new TrialBalanceView(start, end, BigDecimal.ZERO, BigDecimal.ZERO, List.of());
        }
        List<Long> ids = vouchers.stream().map(FinVoucher::getId).toList();
        List<FinVoucherEntry> entries = entryMapper.selectList(Wrappers.<FinVoucherEntry>lambdaQuery()
                .in(FinVoucherEntry::getVoucherId, ids));

        Map<Long, Agg> aggregates = new HashMap<>();
        for (FinVoucherEntry entry : entries) {
            Agg agg = aggregates.computeIfAbsent(entry.getAccountId(),
                    id -> new Agg(entry.getAccountCode(), entry.getAccountName()));
            agg.debit = agg.debit.add(nz(entry.getDebit()));
            agg.credit = agg.credit.add(nz(entry.getCredit()));
        }
        Map<Long, FinAccount> accounts = accountMapper.selectBatchIds(aggregates.keySet()).stream()
                .collect(java.util.stream.Collectors.toMap(FinAccount::getId, a -> a));

        List<TrialBalanceRow> rows = aggregates.entrySet().stream()
                .map(e -> {
                    FinAccount account = accounts.get(e.getKey());
                    Agg agg = e.getValue();
                    BigDecimal balance = agg.debit.subtract(agg.credit).setScale(4, RoundingMode.HALF_UP);
                    return new TrialBalanceRow(e.getKey(), agg.code, agg.name,
                            account == null ? null : account.getCategory(),
                            account == null ? null : account.getDirection(),
                            agg.debit.setScale(4, RoundingMode.HALF_UP),
                            agg.credit.setScale(4, RoundingMode.HALF_UP), balance);
                })
                .sorted(Comparator.comparing(TrialBalanceRow::code))
                .toList();
        BigDecimal totalDebit = rows.stream().map(TrialBalanceRow::debitTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCredit = rows.stream().map(TrialBalanceRow::creditTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TrialBalanceView(start, end, totalDebit, totalCredit, rows);
    }

    public IncomeStatementView incomeStatement(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        List<FinVoucher> vouchers = voucherMapper.selectList(Wrappers.<FinVoucher>lambdaQuery()
                .eq(FinVoucher::getStatus, VoucherService.POSTED)
                .ge(FinVoucher::getVoucherDate, start)
                .le(FinVoucher::getVoucherDate, end)
                .and(w -> w.isNull(FinVoucher::getSourceType)
                        .or().ne(FinVoucher::getSourceType, VoucherService.SOURCE_PROFIT_CLOSE)));
        List<FinancialReportRow> rows = new ArrayList<>();
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal expense = BigDecimal.ZERO;
        if (!vouchers.isEmpty()) {
            List<Long> ids = vouchers.stream().map(FinVoucher::getId).toList();
            List<FinVoucherEntry> entries = entryMapper.selectList(Wrappers.<FinVoucherEntry>lambdaQuery()
                    .in(FinVoucherEntry::getVoucherId, ids));
            Map<Long, BigDecimal[]> aggregates = aggregate(entries);
            Map<Long, FinAccount> accounts = accounts(aggregates.keySet());
            for (Map.Entry<Long, BigDecimal[]> entry : aggregates.entrySet()) {
                FinAccount account = accounts.get(entry.getKey());
                if (account == null) {
                    continue;
                }
                BigDecimal debit = entry.getValue()[0];
                BigDecimal credit = entry.getValue()[1];
                BigDecimal amount;
                if ("INCOME".equals(account.getCategory())) {
                    amount = credit.subtract(debit);
                    if (amount.signum() > 0) {
                        revenue = revenue.add(amount);
                    }
                } else if ("EXPENSE".equals(account.getCategory())) {
                    amount = debit.subtract(credit);
                    if (amount.signum() > 0) {
                        expense = expense.add(amount);
                    }
                } else {
                    continue;
                }
                if (amount.signum() != 0) {
                    rows.add(new FinancialReportRow(account.getCode(), account.getName(),
                            account.getCategory(), scale2(amount)));
                }
            }
        }
        rows.sort(Comparator.comparing(FinancialReportRow::code));
        return new IncomeStatementView(start, end, scale2(revenue), scale2(expense),
                scale2(revenue.subtract(expense)), rows);
    }

    public BalanceSheetView balanceSheet(LocalDate asOf) {
        LocalDate end = asOf == null ? LocalDate.now() : asOf;
        List<FinVoucher> vouchers = voucherMapper.selectList(Wrappers.<FinVoucher>lambdaQuery()
                .eq(FinVoucher::getStatus, VoucherService.POSTED)
                .le(FinVoucher::getVoucherDate, end));
        List<FinancialReportRow> rows = new ArrayList<>();
        BigDecimal assets = BigDecimal.ZERO;
        BigDecimal liabilities = BigDecimal.ZERO;
        BigDecimal equity = BigDecimal.ZERO;
        BigDecimal unclosedProfit = BigDecimal.ZERO;
        Map<Long, BigDecimal[]> aggregates = new HashMap<>();
        if (!vouchers.isEmpty()) {
            List<Long> ids = vouchers.stream().map(FinVoucher::getId).toList();
            List<FinVoucherEntry> entries = entryMapper.selectList(Wrappers.<FinVoucherEntry>lambdaQuery()
                    .in(FinVoucherEntry::getVoucherId, ids));
            aggregates = aggregate(entries);
        }
        for (FinOpeningBalance opening : openingBalanceMapper.selectList(
                Wrappers.<FinOpeningBalance>lambdaQuery()
                        .eq(FinOpeningBalance::getFiscalYear, end.getYear()))) {
            BigDecimal[] amounts = aggregates.computeIfAbsent(opening.getAccountId(),
                    id -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            amounts[0] = amounts[0].add(nz(opening.getDebitAmount()));
            amounts[1] = amounts[1].add(nz(opening.getCreditAmount()));
        }
        if (!aggregates.isEmpty()) {
            Map<Long, FinAccount> accounts = accounts(aggregates.keySet());
            for (Map.Entry<Long, BigDecimal[]> entry : aggregates.entrySet()) {
                FinAccount account = accounts.get(entry.getKey());
                if (account == null) {
                    continue;
                }
                BigDecimal debit = entry.getValue()[0];
                BigDecimal credit = entry.getValue()[1];
                if ("INCOME".equals(account.getCategory())) {
                    unclosedProfit = unclosedProfit.add(credit.subtract(debit));
                    continue;
                }
                if ("EXPENSE".equals(account.getCategory())) {
                    unclosedProfit = unclosedProfit.subtract(debit.subtract(credit));
                    continue;
                }
                BigDecimal amount;
                if ("ASSET".equals(account.getCategory())) {
                    amount = debit.subtract(credit);
                    assets = assets.add(amount);
                } else if ("LIABILITY".equals(account.getCategory())) {
                    amount = credit.subtract(debit);
                    liabilities = liabilities.add(amount);
                } else if ("EQUITY".equals(account.getCategory())) {
                    amount = credit.subtract(debit);
                    equity = equity.add(amount);
                } else {
                    continue;
                }
                if (amount.signum() != 0) {
                    rows.add(new FinancialReportRow(account.getCode(), account.getName(),
                            account.getCategory(), scale2(amount)));
                }
            }
        }
        if (unclosedProfit.signum() != 0) {
            rows.add(new FinancialReportRow("UNCLOSED", "本期未结转损益", "EQUITY", scale2(unclosedProfit)));
            equity = equity.add(unclosedProfit);
        }
        rows.sort(Comparator.comparing(FinancialReportRow::category).thenComparing(FinancialReportRow::code));
        return new BalanceSheetView(end, scale2(assets), scale2(liabilities), scale2(equity), rows);
    }

    private Map<Long, BigDecimal[]> aggregate(List<FinVoucherEntry> entries) {
        Map<Long, BigDecimal[]> aggregates = new HashMap<>();
        for (FinVoucherEntry entry : entries) {
            BigDecimal[] amounts = aggregates.computeIfAbsent(entry.getAccountId(),
                    id -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            amounts[0] = amounts[0].add(nz(entry.getDebit()));
            amounts[1] = amounts[1].add(nz(entry.getCredit()));
        }
        return aggregates;
    }

    private Map<Long, FinAccount> accounts(java.util.Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return accountMapper.selectBatchIds(ids).stream()
                .collect(java.util.stream.Collectors.toMap(FinAccount::getId, item -> item));
    }

    private BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static class Agg {
        private final String code;
        private final String name;
        private BigDecimal debit = BigDecimal.ZERO;
        private BigDecimal credit = BigDecimal.ZERO;

        private Agg(String code, String name) {
            this.code = code;
            this.name = name;
        }
    }
}
