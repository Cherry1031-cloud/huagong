package com.huagong.erp.platform.finance.ledger.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.finance.ledger.dto.AccountQuery;
import com.huagong.erp.platform.finance.ledger.dto.AccountRequest;
import com.huagong.erp.platform.finance.ledger.dto.AccountView;
import com.huagong.erp.platform.finance.ledger.entity.FinAccount;
import com.huagong.erp.platform.finance.ledger.entity.FinVoucherEntry;
import com.huagong.erp.platform.finance.ledger.mapper.FinAccountMapper;
import com.huagong.erp.platform.finance.ledger.mapper.FinVoucherEntryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountService {

    private static final Set<String> CATEGORIES =
            Set.of("ASSET", "LIABILITY", "EQUITY", "INCOME", "EXPENSE");
    private static final Set<String> DIRECTIONS = Set.of("DEBIT", "CREDIT");

    private final FinAccountMapper accountMapper;
    private final FinVoucherEntryMapper entryMapper;

    public PageResult<AccountView> page(AccountQuery query) {
        var wrapper = Wrappers.<FinAccount>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinAccount::getCode, keyword).or().like(FinAccount::getName, keyword));
        }
        if (StringUtils.hasText(query.getCategory())) {
            wrapper.eq(FinAccount::getCategory, query.getCategory());
        }
        if (query.getStatus() != null) {
            wrapper.eq(FinAccount::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(FinAccount::getCode);
        Page<FinAccount> page = accountMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<AccountView> options() {
        return toViews(accountMapper.selectList(Wrappers.<FinAccount>lambdaQuery()
                .eq(FinAccount::getStatus, 1)
                .orderByAsc(FinAccount::getCode)));
    }

    @Transactional
    public Long create(AccountRequest request) {
        validate(request, null);
        FinAccount account = new FinAccount();
        apply(account, request);
        accountMapper.insert(account);
        return account.getId();
    }

    @Transactional
    public void update(Long id, AccountRequest request) {
        FinAccount account = require(id);
        validate(request, id);
        apply(account, request);
        accountMapper.updateById(account);
    }

    @Transactional
    public void delete(Long id) {
        FinAccount account = require(id);
        Long children = accountMapper.selectCount(Wrappers.<FinAccount>lambdaQuery()
                .eq(FinAccount::getParentId, id));
        if (children != null && children > 0) {
            throw BizException.conflict("存在下级科目，不能删除");
        }
        Long used = entryMapper.selectCount(Wrappers.<FinVoucherEntry>lambdaQuery()
                .eq(FinVoucherEntry::getAccountId, id));
        if (used != null && used > 0) {
            throw BizException.conflict("科目已被凭证使用，不能删除");
        }
        accountMapper.deleteById(id);
    }

    public FinAccount requireByCode(String code) {
        FinAccount account = accountMapper.selectOne(Wrappers.<FinAccount>lambdaQuery()
                .eq(FinAccount::getCode, code)
                .last("limit 1"));
        if (account == null) {
            throw BizException.conflict("缺少会计科目 " + code + "，请先维护科目表");
        }
        return account;
    }

    private void validate(AccountRequest request, Long excludeId) {
        if (!CATEGORIES.contains(request.category())) {
            throw BizException.badRequest("科目类别不合法");
        }
        if (!DIRECTIONS.contains(request.direction())) {
            throw BizException.badRequest("余额方向不合法");
        }
        Long duplicate = accountMapper.selectCount(Wrappers.<FinAccount>lambdaQuery()
                .eq(FinAccount::getCode, request.code().trim())
                .ne(excludeId != null, FinAccount::getId, excludeId));
        if (duplicate != null && duplicate > 0) {
            throw BizException.conflict("科目编码已存在");
        }
        if (request.parentId() != null) {
            FinAccount parent = accountMapper.selectById(request.parentId());
            if (parent == null) {
                throw BizException.badRequest("上级科目不存在");
            }
        }
    }

    private void apply(FinAccount account, AccountRequest request) {
        account.setCode(request.code().trim());
        account.setName(request.name().trim());
        account.setCategory(request.category());
        account.setDirection(request.direction());
        account.setParentId(request.parentId());
        int level = 1;
        if (request.parentId() != null) {
            FinAccount parent = accountMapper.selectById(request.parentId());
            level = parent == null || parent.getLevel() == null ? 2 : parent.getLevel() + 1;
        }
        account.setLevel(level);
        account.setStatus(request.status() == null ? 1 : request.status());
        account.setRemark(request.remark());
    }

    private FinAccount require(Long id) {
        FinAccount account = accountMapper.selectById(id);
        if (account == null) {
            throw BizException.notFound("会计科目不存在");
        }
        return account;
    }

    private List<AccountView> toViews(List<FinAccount> accounts) {
        if (accounts.isEmpty()) {
            return List.of();
        }
        Set<Long> parentIds = accounts.stream().map(FinAccount::getParentId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> parentNames = parentIds.isEmpty() ? Map.of()
                : accountMapper.selectBatchIds(parentIds).stream()
                        .collect(Collectors.toMap(FinAccount::getId, FinAccount::getName));
        return accounts.stream().map(account -> new AccountView(account.getId(), account.getCode(),
                account.getName(), account.getCategory(), account.getDirection(), account.getParentId(),
                account.getParentId() == null ? null : parentNames.get(account.getParentId()),
                account.getLevel(), account.getStatus(), account.getRemark(), account.getCreatedAt())).toList();
    }
}
