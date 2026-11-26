package com.huagong.erp.platform.performance.commission.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.commission.dto.CommissionRuleRequest;
import com.huagong.erp.platform.performance.commission.entity.FinCommissionRule;
import com.huagong.erp.platform.performance.commission.mapper.FinCommissionRuleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class CommissionRuleService {

    private final FinCommissionRuleMapper ruleMapper;

    public PageResult<FinCommissionRule> page(PageParam query) {
        var wrapper = Wrappers.<FinCommissionRule>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(FinCommissionRule::getName, query.getKeyword().trim());
        }
        wrapper.orderByAsc(FinCommissionRule::getMinProfit).orderByAsc(FinCommissionRule::getId);
        Page<FinCommissionRule> page = ruleMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(CommissionRuleRequest request) {
        validate(request);
        FinCommissionRule rule = new FinCommissionRule();
        apply(rule, request);
        ruleMapper.insert(rule);
        return rule.getId();
    }

    @Transactional
    public void update(Long id, CommissionRuleRequest request) {
        FinCommissionRule rule = require(id);
        validate(request);
        apply(rule, request);
        ruleMapper.updateById(rule);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        ruleMapper.deleteById(id);
    }

    private void validate(CommissionRuleRequest request) {
        if (request.maxProfit() != null && request.maxProfit().compareTo(request.minProfit()) <= 0) {
            throw BizException.badRequest("毛利上限必须大于下限");
        }
    }

    private FinCommissionRule require(Long id) {
        FinCommissionRule rule = ruleMapper.selectById(id);
        if (rule == null) {
            throw BizException.notFound("提成规则不存在");
        }
        return rule;
    }

    private void apply(FinCommissionRule rule, CommissionRuleRequest request) {
        rule.setName(request.name());
        rule.setMinProfit(request.minProfit());
        rule.setMaxProfit(request.maxProfit());
        rule.setRate(request.rate());
        rule.setStatus(request.status() == null ? 1 : request.status());
        rule.setRemark(request.remark());
    }
}
