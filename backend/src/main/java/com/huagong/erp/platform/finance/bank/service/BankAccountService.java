package com.huagong.erp.platform.finance.bank.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import com.huagong.erp.platform.finance.bank.dto.BankAccountRequest;
import com.huagong.erp.platform.finance.bank.dto.BankAccountView;
import com.huagong.erp.platform.finance.bank.entity.FinBankAccount;
import com.huagong.erp.platform.finance.bank.entity.FinBankStatement;
import com.huagong.erp.platform.finance.bank.mapper.FinBankAccountMapper;
import com.huagong.erp.platform.finance.bank.mapper.FinBankStatementMapper;
import com.huagong.erp.platform.finance.ledger.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BankAccountService {

    private final FinBankAccountMapper accountMapper;
    private final FinBankStatementMapper statementMapper;
    private final AccountService ledgerAccountService;
    private final CompanyService companyService;

    public PageResult<BankAccountView> page(com.huagong.erp.common.api.PageParam query) {
        var wrapper = Wrappers.<FinBankAccount>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinBankAccount::getName, keyword)
                    .or().like(FinBankAccount::getAccountNo, keyword)
                    .or().like(FinBankAccount::getBankName, keyword));
        }
        if (CompanyContext.get() != null) {
            wrapper.eq(FinBankAccount::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(FinBankAccount::getCompanyId, allowed);
            }
        }
        wrapper.orderByDesc(FinBankAccount::getId);
        Page<FinBankAccount> page = accountMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<BankAccountView> options() {
        var wrapper = Wrappers.<FinBankAccount>lambdaQuery()
                .eq(FinBankAccount::getStatus, 1);
        if (CompanyContext.get() != null) {
            wrapper.eq(FinBankAccount::getCompanyId, CompanyContext.get());
        } else if (!companyService.seesAllCompanies()) {
            java.util.Set<Long> allowed = companyService.accessibleCompanyIds();
            if (allowed.isEmpty()) {
                return List.of();
            }
            wrapper.in(FinBankAccount::getCompanyId, allowed);
        }
        return accountMapper.selectList(wrapper.orderByAsc(FinBankAccount::getId))
                .stream().map(this::toView).toList();
    }

    @Transactional
    public Long create(BankAccountRequest request) {
        validate(request, null);
        FinBankAccount account = new FinBankAccount();
        account.setCompanyId(companyService.resolveForCreate(request.companyId()));
        apply(account, request);
        accountMapper.insert(account);
        return account.getId();
    }

    @Transactional
    public void update(Long id, BankAccountRequest request) {
        FinBankAccount account = require(id);
        validate(request, id);
        apply(account, request);
        accountMapper.updateById(account);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        Long count = statementMapper.selectCount(Wrappers.<FinBankStatement>lambdaQuery()
                .eq(FinBankStatement::getBankAccountId, id));
        if (count != null && count > 0) {
            throw BizException.conflict("该账户已有银行流水，不能删除，请改为停用");
        }
        accountMapper.deleteById(id);
    }

    public Map<Long, String> pageNames(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return accountMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(FinBankAccount::getId, FinBankAccount::getName));
    }

    public FinBankAccount require(Long id) {
        FinBankAccount account = accountMapper.selectById(id);
        if (account == null) {
            throw BizException.notFound("银行账户不存在");
        }
        return account;
    }

    private void validate(BankAccountRequest request, Long excludeId) {
        Long duplicate = accountMapper.selectCount(Wrappers.<FinBankAccount>lambdaQuery()
                .eq(FinBankAccount::getAccountNo, request.accountNo().trim())
                .ne(excludeId != null, FinBankAccount::getId, excludeId));
        if (duplicate != null && duplicate > 0) {
            throw BizException.conflict("银行账号已存在");
        }
        String glCode = StringUtils.hasText(request.glAccountCode()) ? request.glAccountCode() : "1002";
        ledgerAccountService.requireByCode(glCode);
    }

    private void apply(FinBankAccount account, BankAccountRequest request) {
        account.setName(request.name());
        account.setAccountNo(request.accountNo().trim());
        account.setBankName(request.bankName());
        account.setGlAccountCode(StringUtils.hasText(request.glAccountCode())
                ? request.glAccountCode() : "1002");
        account.setCurrency(StringUtils.hasText(request.currency()) ? request.currency() : "CNY");
        account.setOpeningBalance(request.openingBalance() == null ? BigDecimal.ZERO : request.openingBalance());
        account.setStatus(request.status() == null ? 1 : request.status());
        account.setRemark(request.remark());
    }

    private BankAccountView toView(FinBankAccount account) {
        return new BankAccountView(account.getId(), account.getName(), account.getAccountNo(),
                account.getBankName(), account.getGlAccountCode(), account.getCurrency(),
                account.getOpeningBalance(), account.getStatus(), account.getRemark(), account.getCreatedAt());
    }
}
