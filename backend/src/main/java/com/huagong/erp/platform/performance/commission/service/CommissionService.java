package com.huagong.erp.platform.performance.commission.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.platform.performance.commission.dto.CommissionQuery;
import com.huagong.erp.platform.performance.commission.dto.CommissionView;
import com.huagong.erp.platform.performance.commission.entity.FinCommission;
import com.huagong.erp.platform.performance.commission.entity.FinCommissionRule;
import com.huagong.erp.platform.performance.commission.mapper.FinCommissionMapper;
import com.huagong.erp.platform.performance.commission.mapper.FinCommissionRuleMapper;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommissionService {

    public static final String PENDING = "PENDING";

    private final FinCommissionMapper commissionMapper;
    private final FinCommissionRuleMapper ruleMapper;
    private final SysUserMapper userMapper;

    /**
     * 合同完成时按毛利与阶梯规则生成提成，同一合同只生成一次。
     */
    @Transactional
    public void generateForContract(SalContract contract) {
        if (contract.getGrossProfit() == null || contract.getGrossProfit().signum() <= 0
                || contract.getOwnerId() == null) {
            return;
        }
        Long count = commissionMapper.selectCount(Wrappers.<FinCommission>lambdaQuery()
                .eq(FinCommission::getContractId, contract.getId()));
        if (count != null && count > 0) {
            return;
        }
        FinCommissionRule rule = matchRule(contract.getGrossProfit());
        if (rule == null) {
            return;
        }
        FinCommission commission = new FinCommission();
        commission.setContractId(contract.getId());
        commission.setContractCode(contract.getCode());
        commission.setContractTitle(contract.getTitle());
        commission.setUserId(contract.getOwnerId());
        commission.setGrossProfit(contract.getGrossProfit());
        commission.setRate(rule.getRate());
        commission.setAmount(contract.getGrossProfit().multiply(rule.getRate()).setScale(4, RoundingMode.HALF_UP));
        commission.setPeriod(YearMonth.now().toString());
        commission.setStatus(PENDING);
        commission.setRemark("合同完成自动生成（" + rule.getName() + "）");
        commissionMapper.insert(commission);
    }

    public PageResult<CommissionView> page(CommissionQuery query) {
        var wrapper = Wrappers.<FinCommission>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(FinCommission::getContractCode, keyword)
                    .or().like(FinCommission::getContractTitle, keyword));
        }
        if (query.getUserId() != null) {
            wrapper.eq(FinCommission::getUserId, query.getUserId());
        }
        if (StringUtils.hasText(query.getPeriod())) {
            wrapper.eq(FinCommission::getPeriod, query.getPeriod());
        }
        wrapper.orderByDesc(FinCommission::getPeriod).orderByDesc(FinCommission::getId);

        Page<FinCommission> page = commissionMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public BigDecimal sumByUserAndPeriod(Long userId, String period) {
        return commissionMapper.selectList(Wrappers.<FinCommission>lambdaQuery()
                        .eq(FinCommission::getUserId, userId)
                        .eq(FinCommission::getPeriod, period))
                .stream()
                .map(FinCommission::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private FinCommissionRule matchRule(BigDecimal profit) {
        List<FinCommissionRule> rules = ruleMapper.selectList(Wrappers.<FinCommissionRule>lambdaQuery()
                .eq(FinCommissionRule::getStatus, 1)
                .orderByAsc(FinCommissionRule::getMinProfit));
        for (FinCommissionRule rule : rules) {
            boolean aboveMin = profit.compareTo(rule.getMinProfit()) >= 0;
            boolean belowMax = rule.getMaxProfit() == null || profit.compareTo(rule.getMaxProfit()) < 0;
            if (aboveMin && belowMax) {
                return rule;
            }
        }
        return null;
    }

    private List<CommissionView> toViews(List<FinCommission> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = records.stream().map(FinCommission::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user -> user));
        return records.stream().map(commission -> {
            SysUser user = users.get(commission.getUserId());
            return new CommissionView(commission.getId(), commission.getContractId(),
                    commission.getContractCode(), commission.getContractTitle(),
                    commission.getUserId(),
                    user == null ? null : user.getUsername(),
                    user == null ? null : user.getRealName(),
                    commission.getGrossProfit(), commission.getRate(), commission.getAmount(),
                    commission.getPeriod(), commission.getStatus(), commission.getRemark());
        }).toList();
    }
}
