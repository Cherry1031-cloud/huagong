package com.huagong.erp.platform.performance.payroll.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.performance.commission.service.CommissionService;
import com.huagong.erp.platform.performance.payroll.dto.PayrollQuery;
import com.huagong.erp.platform.performance.payroll.dto.PayrollUpdateRequest;
import com.huagong.erp.platform.performance.payroll.dto.PayrollView;
import com.huagong.erp.platform.performance.payroll.entity.HrPayroll;
import com.huagong.erp.platform.performance.payroll.mapper.HrPayrollMapper;
import com.huagong.erp.platform.performance.salary.entity.HrSalaryConfig;
import com.huagong.erp.platform.performance.salary.service.SalaryConfigService;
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
public class PayrollService {

    public static final String DRAFT = "DRAFT";
    public static final String PAID = "PAID";

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final HrPayrollMapper payrollMapper;
    private final SalaryConfigService salaryConfigService;
    private final CommissionService commissionService;
    private final SysUserMapper userMapper;

    @Transactional
    public int generate(String period) {
        List<HrSalaryConfig> configs = salaryConfigService.activeConfigs();
        int changed = 0;
        for (HrSalaryConfig config : configs) {
            HrPayroll payroll = payrollMapper.selectOne(Wrappers.<HrPayroll>lambdaQuery()
                    .eq(HrPayroll::getPeriod, period)
                    .eq(HrPayroll::getUserId, config.getUserId())
                    .last("limit 1"));
            if (payroll != null && PAID.equals(payroll.getStatus())) {
                continue;
            }
            BigDecimal commission = money(commissionService.sumByUserAndPeriod(config.getUserId(), period));
            BigDecimal base = money(config.getBaseSalary());
            if (payroll == null) {
                payroll = new HrPayroll();
                payroll.setPeriod(period);
                payroll.setUserId(config.getUserId());
                payroll.setBaseSalary(base);
                payroll.setCommissionAmount(commission);
                payroll.setBonusAmount(ZERO);
                payroll.setDeductionAmount(ZERO);
                payroll.setNetAmount(base.add(commission));
                payroll.setStatus(DRAFT);
                payrollMapper.insert(payroll);
            } else {
                payroll.setBaseSalary(base);
                payroll.setCommissionAmount(commission);
                payroll.setNetAmount(net(base, commission, payroll.getBonusAmount(), payroll.getDeductionAmount()));
                payrollMapper.updateById(payroll);
            }
            changed++;
        }
        return changed;
    }

    public PayrollView get(Long id) {
        HrPayroll payroll = require(id);
        SysUser user = payroll.getUserId() == null ? null : userMapper.selectById(payroll.getUserId());
        return toView(payroll, user);
    }

    public PageResult<PayrollView> page(PayrollQuery query) {
        String period = StringUtils.hasText(query.getPeriod()) ? query.getPeriod() : YearMonth.now().toString();
        var wrapper = Wrappers.<HrPayroll>lambdaQuery().eq(HrPayroll::getPeriod, period);
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            Set<Long> userIds = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                            .and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword)))
                    .stream().map(SysUser::getId).collect(Collectors.toSet());
            if (userIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, query.getCurrent(), query.getSize());
            }
            wrapper.in(HrPayroll::getUserId, userIds);
        }
        if (StringUtils.hasText(query.getStatus())) {
            wrapper.eq(HrPayroll::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(HrPayroll::getUserId).orderByDesc(HrPayroll::getId);

        Page<HrPayroll> page = payrollMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public void update(Long id, PayrollUpdateRequest request) {
        HrPayroll payroll = require(id);
        if (!DRAFT.equals(payroll.getStatus())) {
            throw BizException.conflict("已发放的工资单不能修改");
        }
        BigDecimal bonus = request.bonusAmount() == null ? ZERO : request.bonusAmount();
        BigDecimal deduction = request.deductionAmount() == null ? ZERO : request.deductionAmount();
        payroll.setBonusAmount(bonus);
        payroll.setDeductionAmount(deduction);
        payroll.setNetAmount(net(payroll.getBaseSalary(), payroll.getCommissionAmount(), bonus, deduction));
        if (request.remark() != null) {
            payroll.setRemark(request.remark());
        }
        payrollMapper.updateById(payroll);
    }

    @Transactional
    public void pay(Long id) {
        HrPayroll payroll = require(id);
        if (!DRAFT.equals(payroll.getStatus())) {
            throw BizException.conflict("工资单已发放");
        }
        payroll.setStatus(PAID);
        payrollMapper.updateById(payroll);
    }

    private BigDecimal net(BigDecimal base, BigDecimal commission, BigDecimal bonus, BigDecimal deduction) {
        return money(base).add(money(commission)).add(money(bonus)).subtract(money(deduction));
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private HrPayroll require(Long id) {
        HrPayroll payroll = payrollMapper.selectById(id);
        if (payroll == null) {
            throw BizException.notFound("工资单不存在");
        }
        return payroll;
    }

    private PayrollView toView(HrPayroll payroll, SysUser user) {
        return new PayrollView(payroll.getId(), payroll.getPeriod(), payroll.getUserId(),
                user == null ? null : user.getUsername(),
                user == null ? null : user.getRealName(),
                payroll.getBaseSalary(), payroll.getCommissionAmount(), payroll.getBonusAmount(),
                payroll.getDeductionAmount(), payroll.getNetAmount(), payroll.getStatus(),
                payroll.getRemark(), payroll.getCreatedAt());
    }

    private List<PayrollView> toViews(List<HrPayroll> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = records.stream().map(HrPayroll::getUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user -> user));
        return records.stream().map(payroll -> toView(payroll, users.get(payroll.getUserId()))).toList();
    }
}
