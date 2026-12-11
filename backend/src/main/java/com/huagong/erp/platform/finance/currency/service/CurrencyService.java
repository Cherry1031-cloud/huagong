package com.huagong.erp.platform.finance.currency.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.finance.currency.dto.CurrencyRequest;
import com.huagong.erp.platform.finance.currency.dto.CurrencyView;
import com.huagong.erp.platform.finance.currency.entity.FinCurrency;
import com.huagong.erp.platform.finance.currency.mapper.FinCurrencyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CurrencyService {

    public static final String BASE_CURRENCY = "CNY";

    private final FinCurrencyMapper currencyMapper;

    public PageResult<CurrencyView> page(PageParam query) {
        var wrapper = Wrappers.<FinCurrency>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinCurrency::getCode, keyword).or().like(FinCurrency::getName, keyword));
        }
        wrapper.orderByAsc(FinCurrency::getCode);
        Page<FinCurrency> page = currencyMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<CurrencyView> options() {
        return currencyMapper.selectList(Wrappers.<FinCurrency>lambdaQuery()
                .eq(FinCurrency::getStatus, 1)
                .orderByAsc(FinCurrency::getCode)).stream().map(this::toView).toList();
    }

    public BigDecimal requireRate(String code) {
        String currency = StringUtils.hasText(code) ? code.trim().toUpperCase(Locale.ROOT) : BASE_CURRENCY;
        if (BASE_CURRENCY.equals(currency)) {
            return BigDecimal.ONE;
        }
        FinCurrency record = currencyMapper.selectOne(Wrappers.<FinCurrency>lambdaQuery()
                .eq(FinCurrency::getCode, currency)
                .last("limit 1"));
        if (record == null || !Integer.valueOf(1).equals(record.getStatus())) {
            throw BizException.badRequest("币种不存在或已停用：" + currency);
        }
        return record.getRateToBase();
    }

    @Transactional
    public Long create(CurrencyRequest request) {
        String code = normalize(request.code());
        ensureUnique(code, null);
        FinCurrency currency = new FinCurrency();
        apply(currency, request, code);
        currencyMapper.insert(currency);
        return currency.getId();
    }

    @Transactional
    public void update(Long id, CurrencyRequest request) {
        FinCurrency currency = require(id);
        String code = normalize(request.code());
        ensureUnique(code, id);
        if (BASE_CURRENCY.equals(currency.getCode()) && !BASE_CURRENCY.equals(code)) {
            throw BizException.conflict("本位币编码不能修改");
        }
        apply(currency, request, code);
        currencyMapper.updateById(currency);
    }

    @Transactional
    public void delete(Long id) {
        FinCurrency currency = require(id);
        if (BASE_CURRENCY.equals(currency.getCode())) {
            throw BizException.conflict("本位币不能删除");
        }
        currencyMapper.deleteById(id);
    }

    private void apply(FinCurrency currency, CurrencyRequest request, String code) {
        currency.setCode(code);
        currency.setName(request.name().trim());
        currency.setSymbol(request.symbol());
        currency.setRateToBase(BASE_CURRENCY.equals(code) ? BigDecimal.ONE : request.rateToBase());
        currency.setStatus(BASE_CURRENCY.equals(code) ? 1
                : (request.status() == null ? 1 : request.status()));
        currency.setRemark(request.remark());
    }

    private String normalize(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private void ensureUnique(String code, Long excludeId) {
        Long count = currencyMapper.selectCount(Wrappers.<FinCurrency>lambdaQuery()
                .eq(FinCurrency::getCode, code)
                .ne(excludeId != null, FinCurrency::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("币种编码已存在");
        }
    }

    private FinCurrency require(Long id) {
        FinCurrency currency = currencyMapper.selectById(id);
        if (currency == null) {
            throw BizException.notFound("币种不存在");
        }
        return currency;
    }

    private CurrencyView toView(FinCurrency currency) {
        return new CurrencyView(currency.getId(), currency.getCode(), currency.getName(),
                currency.getSymbol(), currency.getRateToBase(), currency.getStatus(),
                currency.getRemark(), currency.getCreatedAt());
    }
}
