package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.tenant.dto.TenantBillRequest;
import com.huagong.erp.platform.tenant.dto.TenantBillView;
import com.huagong.erp.platform.tenant.dto.TenantPlanView;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import com.huagong.erp.platform.tenant.mapper.SysTenantBillMapper;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class TenantBillingService {

    public static final String UNPAID = "UNPAID";
    public static final String PAID = "PAID";
    public static final String VOID = "VOID";

    private static final List<TenantPlanView> PLANS = List.of(
            new TenantPlanView("BASIC", "基础版", new BigDecimal("99.00"), 10, new BigDecimal("10.00")),
            new TenantPlanView("STANDARD", "标准版", new BigDecimal("199.00"), 50, new BigDecimal("10.00")),
            new TenantPlanView("PRO", "专业版", new BigDecimal("399.00"), 200, new BigDecimal("10.00")));

    private final SysTenantBillMapper billMapper;
    private final SysTenantMapper tenantMapper;

    public List<TenantPlanView> plans() {
        TenantAccess.requirePlatform();
        return PLANS;
    }

    public PageResult<TenantBillView> page(Long tenantId, PageParam query) {
        TenantAccess.requirePlatform();
        requireTenant(tenantId);
        Page<SysTenantBill> page = billMapper.selectPage(query.toPage(),
                Wrappers.<SysTenantBill>lambdaQuery()
                        .eq(SysTenantBill::getTenantId, tenantId)
                        .orderByDesc(SysTenantBill::getPeriodStart)
                        .orderByDesc(SysTenantBill::getId));
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(Long tenantId, TenantBillRequest request) {
        TenantAccess.requirePlatform();
        SysTenant tenant = requireTenant(tenantId);
        if (request.periodStart().isAfter(request.periodEnd())) {
            throw BizException.badRequest("账期开始日期不能晚于结束日期");
        }
        Long overlaps = billMapper.selectCount(Wrappers.<SysTenantBill>lambdaQuery()
                .eq(SysTenantBill::getTenantId, tenantId)
                .ne(SysTenantBill::getStatus, VOID)
                .le(SysTenantBill::getPeriodStart, request.periodEnd())
                .ge(SysTenantBill::getPeriodEnd, request.periodStart()));
        if (overlaps != null && overlaps > 0) {
            throw BizException.conflict("该账期已存在账单");
        }

        String planCode = StringUtils.hasText(request.plan())
                ? request.plan().trim().toUpperCase() : tenant.getPlan();
        TenantPlanView plan = plan(planCode);
        int seats = request.seats() == null
                ? (tenant.getMaxUsers() == null ? plan.includedUsers() : tenant.getMaxUsers())
                : request.seats();
        if (seats < 1) {
            throw BizException.badRequest("用户数必须大于 0");
        }
        long months = ChronoUnit.MONTHS.between(
                request.periodStart().withDayOfMonth(1), request.periodEnd().withDayOfMonth(1)) + 1;
        BigDecimal monthly = plan.monthlyPrice()
                .add(plan.extraSeatPrice().multiply(BigDecimal.valueOf(Math.max(0, seats - plan.includedUsers()))));
        BigDecimal amount = monthly.multiply(BigDecimal.valueOf(Math.max(1, months)))
                .setScale(4, RoundingMode.HALF_UP);

        SysTenantBill bill = new SysTenantBill();
        bill.setTenantId(tenantId);
        bill.setBillNo(nextBillNo());
        bill.setPlan(plan.code());
        bill.setSeats(seats);
        bill.setPeriodStart(request.periodStart());
        bill.setPeriodEnd(request.periodEnd());
        bill.setAmount(amount);
        bill.setStatus(UNPAID);
        bill.setRemark(request.remark());
        billMapper.insert(bill);
        return bill.getId();
    }

    @Transactional
    public void pay(Long billId) {
        TenantAccess.requirePlatform();
        SysTenantBill bill = requireBill(billId);
        if (!UNPAID.equals(bill.getStatus())) {
            throw BizException.conflict("只有未支付账单可以收款");
        }
        bill.setStatus(PAID);
        bill.setPaidAt(LocalDateTime.now());
        billMapper.updateById(bill);

        SysTenant tenant = tenantMapper.selectById(bill.getTenantId());
        if (tenant != null && (tenant.getExpireAt() == null || tenant.getExpireAt().isBefore(bill.getPeriodEnd()))) {
            tenant.setExpireAt(bill.getPeriodEnd());
            tenant.setUpdatedAt(LocalDateTime.now());
            tenantMapper.updateById(tenant);
        }
    }

    @Transactional
    public void voidBill(Long billId) {
        TenantAccess.requirePlatform();
        SysTenantBill bill = requireBill(billId);
        if (!UNPAID.equals(bill.getStatus())) {
            throw BizException.conflict("只有未支付账单可以作废");
        }
        bill.setStatus(VOID);
        billMapper.updateById(bill);
    }

    private SysTenant requireTenant(Long tenantId) {
        SysTenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw BizException.notFound("租户不存在");
        }
        return tenant;
    }

    private SysTenantBill requireBill(Long billId) {
        SysTenantBill bill = billMapper.selectById(billId);
        if (bill == null) {
            throw BizException.notFound("账单不存在");
        }
        return bill;
    }

    private static TenantPlanView plan(String code) {
        return PLANS.stream()
                .filter(item -> item.code().equals(code))
                .findFirst()
                .orElseThrow(() -> BizException.badRequest("套餐不合法"));
    }

    private static String nextBillNo() {
        return "BL" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private TenantBillView toView(SysTenantBill bill) {
        return new TenantBillView(bill.getId(), bill.getTenantId(), bill.getBillNo(), bill.getPlan(),
                bill.getSeats(), bill.getPeriodStart(), bill.getPeriodEnd(), bill.getAmount(),
                bill.getStatus(), bill.getPaidAt(), bill.getRemark(), bill.getCreatedAt());
    }
}
