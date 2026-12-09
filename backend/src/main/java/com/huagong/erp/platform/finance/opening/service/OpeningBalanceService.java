package com.huagong.erp.platform.finance.opening.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.finance.ledger.entity.FinAccount;
import com.huagong.erp.platform.finance.ledger.mapper.FinAccountMapper;
import com.huagong.erp.platform.finance.opening.dto.OpeningBalanceEntryRequest;
import com.huagong.erp.platform.finance.opening.dto.OpeningBalanceRequest;
import com.huagong.erp.platform.finance.opening.dto.OpeningBalanceRow;
import com.huagong.erp.platform.finance.opening.dto.OpeningBalanceView;
import com.huagong.erp.platform.finance.opening.entity.FinOpeningBalance;
import com.huagong.erp.platform.finance.opening.mapper.FinOpeningBalanceMapper;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OpeningBalanceService {

    private static final Set<String> BALANCE_CATEGORIES = Set.of("ASSET", "LIABILITY", "EQUITY");
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final FinOpeningBalanceMapper openingMapper;
    private final FinAccountMapper accountMapper;
    private final CompanyService companyService;

    public OpeningBalanceView view(Integer year) {
        int fiscalYear = year == null ? java.time.LocalDate.now().getYear() : year;
        Long companyId = currentCompany();
        List<FinAccount> accounts = accountMapper.selectList(Wrappers.<FinAccount>lambdaQuery()
                .in(FinAccount::getCategory, BALANCE_CATEGORIES)
                .eq(FinAccount::getStatus, 1)
                .orderByAsc(FinAccount::getCode));
        Map<Long, FinOpeningBalance> saved = openingMapper.selectList(
                        Wrappers.<FinOpeningBalance>lambdaQuery()
                                .eq(FinOpeningBalance::getFiscalYear, fiscalYear)
                                .and(w -> w.eq(FinOpeningBalance::getCompanyId, companyId)
                                        .or().isNull(FinOpeningBalance::getCompanyId)))
                .stream().collect(Collectors.toMap(FinOpeningBalance::getAccountId, item -> item));
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;
        List<OpeningBalanceRow> rows = new ArrayList<>();
        for (FinAccount account : accounts) {
            FinOpeningBalance balance = saved.get(account.getId());
            BigDecimal debit = balance == null ? ZERO : balance.getDebitAmount();
            BigDecimal credit = balance == null ? ZERO : balance.getCreditAmount();
            totalDebit = totalDebit.add(debit);
            totalCredit = totalCredit.add(credit);
            rows.add(new OpeningBalanceRow(account.getId(), account.getCode(), account.getName(),
                    account.getCategory(), account.getDirection(), debit, credit));
        }
        return new OpeningBalanceView(fiscalYear, totalDebit, totalCredit, rows);
    }

    @Transactional
    public void save(OpeningBalanceRequest request) {
        Integer year = request.year();
        Long companyId = request.companyId() == null ? currentCompany() : request.companyId();
        companyService.assertAccess(companyId);
        List<OpeningBalanceEntryRequest> entries = request.entries() == null
                ? List.of() : request.entries();
        Set<Long> accountIds = entries.stream().map(OpeningBalanceEntryRequest::accountId)
                .collect(Collectors.toSet());
        Map<Long, FinAccount> accounts = accountIds.isEmpty() ? Map.of()
                : accountMapper.selectBatchIds(accountIds).stream()
                        .collect(Collectors.toMap(FinAccount::getId, Function.identity()));
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;
        List<FinOpeningBalance> valid = new ArrayList<>();
        for (OpeningBalanceEntryRequest entry : entries) {
            FinAccount account = accounts.get(entry.accountId());
            if (account == null) {
                throw BizException.badRequest("会计科目不存在");
            }
            if (!BALANCE_CATEGORIES.contains(account.getCategory())) {
                throw BizException.badRequest("只有资产/负债/权益科目可以录入期初余额");
            }
            BigDecimal debit = scale(entry.debit());
            BigDecimal credit = scale(entry.credit());
            if (debit.signum() < 0 || credit.signum() < 0) {
                throw BizException.badRequest("期初金额不能为负");
            }
            if (debit.signum() > 0 && credit.signum() > 0) {
                throw BizException.badRequest("同一科目不能同时录入借方和贷方期初");
            }
            if (debit.signum() == 0 && credit.signum() == 0) {
                continue;
            }
            totalDebit = totalDebit.add(debit);
            totalCredit = totalCredit.add(credit);
            FinOpeningBalance balance = new FinOpeningBalance();
            balance.setCompanyId(companyId);
            balance.setFiscalYear(year);
            balance.setAccountId(account.getId());
            balance.setDebitAmount(debit);
            balance.setCreditAmount(credit);
            valid.add(balance);
        }
        if (totalDebit.compareTo(totalCredit) != 0) {
            throw BizException.badRequest("期初借贷不平衡：借方 " + totalDebit.toPlainString()
                    + "，贷方 " + totalCredit.toPlainString());
        }
        openingMapper.hardDeleteByYear(year, companyId);
        for (FinOpeningBalance balance : valid) {
            openingMapper.insert(balance);
        }
    }

    private Long currentCompany() {
        Long companyId = CompanyContext.get();
        return companyId == null ? companyService.resolveForCreate() : companyId;
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value == null ? ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }
}
