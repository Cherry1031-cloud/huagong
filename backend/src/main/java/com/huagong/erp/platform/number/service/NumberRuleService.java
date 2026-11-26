package com.huagong.erp.platform.number.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.number.dto.NumberRuleRequest;
import com.huagong.erp.platform.number.entity.SysNumberRule;
import com.huagong.erp.platform.number.mapper.SysNumberRuleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NumberRuleService {

    private final SysNumberRuleMapper ruleMapper;

    public List<SysNumberRule> list() {
        return ruleMapper.selectList(Wrappers.<SysNumberRule>lambdaQuery()
                .orderByAsc(SysNumberRule::getCode));
    }

    @Transactional
    public Long create(NumberRuleRequest request) {
        ensureCodeUnique(request.code(), null);
        validatePattern(request.datePattern());
        SysNumberRule rule = new SysNumberRule();
        apply(rule, request);
        rule.setCurrentSeq(0L);
        rule.setCurrentPeriod("");
        ruleMapper.insert(rule);
        return rule.getId();
    }

    @Transactional
    public void update(Long id, NumberRuleRequest request) {
        SysNumberRule rule = requireRule(id);
        ensureCodeUnique(request.code(), id);
        validatePattern(request.datePattern());
        apply(rule, request);
        ruleMapper.updateById(rule);
    }

    @Transactional
    public void delete(Long id) {
        requireRule(id);
        ruleMapper.deleteById(id);
    }

    /**
     * Computes the next number without consuming it.
     */
    public String preview(String code) {
        SysNumberRule rule = requireEnabledRule(code);
        String period = period(rule);
        long next = period.equals(rule.getCurrentPeriod()) ? rule.getCurrentSeq() + 1 : 1;
        return format(rule, period, next);
    }

    /**
     * Consumes the next number. The row lock serializes concurrent callers.
     */
    @Transactional
    public String next(String code) {
        SysNumberRule rule = ruleMapper.selectByCodeForUpdate(code);
        if (rule == null) {
            throw BizException.notFound("编号规则不存在：" + code);
        }
        if (!Integer.valueOf(1).equals(rule.getStatus())) {
            throw BizException.conflict("编号规则已停用：" + code);
        }

        String period = period(rule);
        long next = period.equals(rule.getCurrentPeriod()) ? rule.getCurrentSeq() + 1 : 1;
        rule.setCurrentPeriod(period);
        rule.setCurrentSeq(next);
        ruleMapper.updateById(rule);
        return format(rule, period, next);
    }

    private SysNumberRule requireRule(Long id) {
        SysNumberRule rule = ruleMapper.selectById(id);
        if (rule == null) {
            throw BizException.notFound("编号规则不存在");
        }
        return rule;
    }

    private SysNumberRule requireEnabledRule(String code) {
        SysNumberRule rule = ruleMapper.selectOne(Wrappers.<SysNumberRule>lambdaQuery()
                .eq(SysNumberRule::getCode, code)
                .last("limit 1"));
        if (rule == null) {
            throw BizException.notFound("编号规则不存在：" + code);
        }
        if (!Integer.valueOf(1).equals(rule.getStatus())) {
            throw BizException.conflict("编号规则已停用：" + code);
        }
        return rule;
    }

    private void ensureCodeUnique(String code, Long excludeId) {
        Long count = ruleMapper.selectCount(Wrappers.<SysNumberRule>lambdaQuery()
                .eq(SysNumberRule::getCode, code)
                .ne(excludeId != null, SysNumberRule::getId, excludeId));
        if (count != null && count > 0) {
            throw BizException.conflict("编号规则编码已存在");
        }
    }

    private void validatePattern(String pattern) {
        if (!StringUtils.hasText(pattern)) {
            return;
        }
        try {
            DateTimeFormatter.ofPattern(pattern);
        } catch (IllegalArgumentException | DateTimeParseException ex) {
            throw BizException.badRequest("日期格式不合法：" + pattern);
        }
    }

    private void apply(SysNumberRule rule, NumberRuleRequest request) {
        rule.setCode(request.code());
        rule.setName(request.name());
        rule.setPrefix(request.prefix() == null ? "" : request.prefix());
        rule.setDatePattern(request.datePattern() == null ? "" : request.datePattern());
        rule.setSeqLength(request.seqLength() == null ? 4 : request.seqLength());
        rule.setResetCycle(request.resetCycle());
        rule.setStatus(request.status() == null ? 1 : request.status());
    }

    private String period(SysNumberRule rule) {
        if ("NEVER".equals(rule.getResetCycle())) {
            return "";
        }
        String pattern = StringUtils.hasText(rule.getDatePattern())
                ? rule.getDatePattern()
                : switch (rule.getResetCycle()) {
                    case "MONTHLY" -> "yyyyMM";
                    case "YEARLY" -> "yyyy";
                    default -> "yyyyMMdd";
                };
        return LocalDate.now().format(DateTimeFormatter.ofPattern(pattern));
    }

    private String format(SysNumberRule rule, String period, long seq) {
        String number = String.format("%0" + rule.getSeqLength() + "d", seq);
        return (rule.getPrefix() == null ? "" : rule.getPrefix()) + period + number;
    }
}
