package com.huagong.erp.platform.finance.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.finance.ledger.dto.TrialBalanceRow;
import com.huagong.erp.platform.finance.ledger.dto.TrialBalanceView;
import com.huagong.erp.platform.finance.ledger.entity.FinAccount;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucher;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucherEntry;
import com.huagong.erp.platform.finance.ledger.mapper.FinAccountMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherEntryMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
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
