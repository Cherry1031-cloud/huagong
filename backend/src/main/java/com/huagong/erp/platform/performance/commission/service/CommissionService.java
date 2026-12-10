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
import com.huagong.erp.platform.hr.employee.service.EmployeeDirectory;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.sreturn.entity.SalReturn;
import com.huagong.erp.platform.sales.sreturn.entity.SalReturnItem;
import com.huagong.erp.platform.sales.sreturn.mapper.SalReturnItemMapper;
import com.huagong.erp.platform.sales.sreturn.mapper.SalReturnMapper;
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

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final FinCommissionMapper commissionMapper;
    private final FinCommissionRuleMapper ruleMapper;
    private final SalReturnMapper returnMapper;
    private final SalReturnItemMapper returnItemMapper;
    private final SysUserMapper userMapper;
    private final EmployeeDirectory employeeDirectory;

    /**
     * 合同完成时按毛利生成提成；若已有提成则按退货累计毛利重算。
     */
    @Transactional
    public void generateForContract(SalContract contract) {
        refreshForContract(contract);
    }

    /**
     * 按合同当前毛利扣减已确认销售退货毛利后重算提成，
     * 差额记入冲回金额。合同未完成且没有历史提成时不生成。
     */
    @Transactional
    public void refreshForContract(SalContract contract) {
        FinCommission existing = commissionMapper.selectOne(Wrappers.<FinCommission>lambdaQuery()
                .eq(FinCommission::getContractId, contract.getId())
                .last("limit 1"));
        if (existing == null
                && (contract.getGrossProfit() == null || contract.getGrossProfit().signum() <= 0
                || contract.getOwnerId() == null)) {
            return;
        }
        BigDecimal rate0 = contract.getExchangeRate() == null ? BigDecimal.ONE : contract.getExchangeRate();
        BigDecimal baseGross;
        BigDecimal deliveredCost = nz(contract.getDeliveredCostAmount());
        if (deliveredCost.signum() > 0) {
            baseGross = nz(contract.getAmountExclTax()).multiply(rate0)
                    .subtract(deliveredCost).max(ZERO).setScale(4, RoundingMode.HALF_UP);
        } else {
            baseGross = nz(contract.getBaseGrossProfit()).signum() > 0
                    ? contract.getBaseGrossProfit() : nz(contract.getGrossProfit());
        }
        BigDecimal returnedProfit = confirmedReturnProfit(contract).multiply(rate0)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal effectiveProfit = baseGross.subtract(returnedProfit).max(ZERO);
        FinCommissionRule rule = matchRule(effectiveProfit);
        BigDecimal rate = rule == null
                ? (existing == null ? null : nz(existing.getRate()))
                : rule.getRate();
        if (rate == null) {
            return;
        }
        BigDecimal newAmount = effectiveProfit.multiply(rate).setScale(4, RoundingMode.HALF_UP);
        if (existing == null) {
            if (newAmount.signum() <= 0) {
                return;
            }
            FinCommission commission = new FinCommission();
            commission.setContractId(contract.getId());
            commission.setContractCode(contract.getCode());
            commission.setContractTitle(contract.getTitle());
            commission.setUserId(contract.getOwnerId());
            commission.setEmployeeId(contract.getEmployeeId());
            commission.setEmployeeNo(contract.getEmployeeNo());
            commission.setEmployeeName(contract.getEmployeeName());
            commission.setEmployeeDeptId(contract.getEmployeeDeptId());
            commission.setGrossProfit(effectiveProfit);
            commission.setRate(rate);
            commission.setAmount(newAmount);
            commission.setOriginalAmount(newAmount);
            commission.setReversedAmount(ZERO);
            commission.setPeriod(YearMonth.now().toString());
            commission.setStatus(PENDING);
            commission.setRemark("合同完成自动生成（" + rule.getName() + "）");
            commissionMapper.insert(commission);
            return;
        }
        BigDecimal original = nz(existing.getOriginalAmount()).signum() > 0
                ? existing.getOriginalAmount() : nz(existing.getAmount());
        existing.setGrossProfit(effectiveProfit);
        existing.setRate(rate);
        existing.setAmount(newAmount);
        existing.setOriginalAmount(original);
        existing.setReversedAmount(original.subtract(newAmount).max(ZERO));
        if (returnedProfit.signum() > 0) {
            existing.setRemark("退货冲回后净提成");
        }
        commissionMapper.updateById(existing);
    }

    /**
     * 已确认、关联合同的销售退货毛利（不含税金额 - 成本）。
     */
    private BigDecimal confirmedReturnProfit(SalContract contract) {
        List<SalReturn> returns = returnMapper.selectList(Wrappers.<SalReturn>lambdaQuery()
                .eq(SalReturn::getContractId, contract.getId())
                .eq(SalReturn::getStatus, "CONFIRMED"));
        if (returns.isEmpty()) {
            return ZERO;
        }
        List<Long> ids = returns.stream().map(SalReturn::getId).toList();
        List<SalReturnItem> items = returnItemMapper.selectList(Wrappers.<SalReturnItem>lambdaQuery()
                .in(SalReturnItem::getReturnId, ids));
        BigDecimal amount = items.stream().map(SalReturnItem::getAmount).filter(Objects::nonNull)
                .reduce(ZERO, BigDecimal::add);
        BigDecimal cost = items.stream()
                .map(item -> nz(item.getCostPrice()).multiply(nz(item.getQuantity())))
                .reduce(ZERO, BigDecimal::add);
        BigDecimal taxRate = nz(contract.getTaxRate());
        BigDecimal amountExclTax = amount.divide(BigDecimal.ONE.add(taxRate), 4, RoundingMode.HALF_UP);
        return amountExclTax.subtract(cost).max(ZERO);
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
        if (query.getEmployeeId() != null) {
            wrapper.eq(FinCommission::getEmployeeId, query.getEmployeeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(FinCommission::getEmployeeDeptId, query.getDeptId());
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

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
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
                    commission.getEmployeeName() != null
                            ? commission.getEmployeeName()
                            : (user == null ? null : user.getRealName()),
                    commission.getEmployeeId(), commission.getEmployeeNo(),
                    commission.getGrossProfit(), commission.getRate(), commission.getAmount(),
                    commission.getOriginalAmount(), commission.getReversedAmount(),
                    commission.getPeriod(), commission.getStatus(), commission.getRemark());
        }).toList();
    }
}
