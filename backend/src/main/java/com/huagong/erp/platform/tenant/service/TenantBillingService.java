package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.notification.service.NotificationService;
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
    private final NotificationService notificationService;
    private final DunningNotifier dunningNotifier;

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

    /**
     * Bills of the caller's own tenant, for the tenant administrator's
     * self-service billing page.
     */
    public PageResult<TenantBillView> myBills(PageParam query) {
        if (!CurrentUser.require().roles().contains("R_SUPER")) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有租户管理员可以查看账单");
        }
        Page<SysTenantBill> page = billMapper.selectPage(query.toPage(),
                Wrappers.<SysTenantBill>lambdaQuery()
                        .eq(SysTenantBill::getTenantId, TenantContext.getOrDefault())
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
        SysTenantBill bill = buildBill(tenantId, plan, seats,
                request.periodStart(), request.periodEnd(), request.remark());
        billMapper.insert(bill);
        notificationService.notifyTenantBill(bill, tenant.getName(), false);
        dunningNotifier.enqueue(tenant, bill, false);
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

    /**
     * Generates the next cycle for auto-renew tenants expiring within 14 days.
     * Safe to run repeatedly; existing overlapping bills are skipped.
     */
    @Transactional
    public int autoRenew(LocalDate today) {
        List<SysTenant> tenants = tenantMapper.selectList(Wrappers.<SysTenant>lambdaQuery()
                .eq(SysTenant::getStatus, 1)
                .eq(SysTenant::getAutoRenew, 1)
                .isNotNull(SysTenant::getExpireAt)
                .le(SysTenant::getExpireAt, today.plusDays(14)));
        int created = 0;
        for (SysTenant tenant : tenants) {
            LocalDate start = tenant.getExpireAt().plusDays(1);
            LocalDate end = start.plusMonths(1).minusDays(1);
            Long overlaps = billMapper.selectCount(Wrappers.<SysTenantBill>lambdaQuery()
                    .eq(SysTenantBill::getTenantId, tenant.getId())
                    .ne(SysTenantBill::getStatus, VOID)
                    .le(SysTenantBill::getPeriodStart, end)
                    .ge(SysTenantBill::getPeriodEnd, start));
            if (overlaps != null && overlaps > 0) {
                continue;
            }
            TenantPlanView plan = plan(tenant.getPlan() == null ? "STANDARD" : tenant.getPlan());
            int seats = tenant.getMaxUsers() == null ? plan.includedUsers() : tenant.getMaxUsers();
            SysTenantBill bill = buildBill(tenant.getId(), plan, seats, start, end, "自动续费");
            billMapper.insert(bill);
            notificationService.notifyTenantBill(bill, tenant.getName(), false);
            dunningNotifier.enqueue(tenant, bill, false);
            created++;
        }
        return created;
    }

    /**
     * Marks overdue unpaid bills as notified and raises platform notifications.
     */
    @Transactional
    public int markOverdue(LocalDate today) {
        List<SysTenantBill> bills = billMapper.selectList(Wrappers.<SysTenantBill>lambdaQuery()
                .eq(SysTenantBill::getStatus, UNPAID)
                .lt(SysTenantBill::getPeriodEnd, today)
                .isNull(SysTenantBill::getNotifiedAt));
        if (bills.isEmpty()) {
            return 0;
        }
        for (SysTenantBill bill : bills) {
            bill.setNotifiedAt(LocalDateTime.now());
            billMapper.updateById(bill);
            SysTenant tenant = tenantMapper.selectById(bill.getTenantId());
            String tenantName = tenant == null ? "租户" : tenant.getName();
            notificationService.notifyTenantBill(bill, tenantName, true);
            if (tenant != null) {
                dunningNotifier.enqueue(tenant, bill, true);
            }
        }
        return bills.size();
    }

    private static SysTenantBill buildBill(Long tenantId, TenantPlanView plan, int seats,
                                           LocalDate start, LocalDate end, String remark) {
        SysTenantBill bill = new SysTenantBill();
        bill.setTenantId(tenantId);
        bill.setBillNo(nextBillNo());
        bill.setPlan(plan.code());
        bill.setSeats(seats);
        bill.setPeriodStart(start);
        bill.setPeriodEnd(end);
        bill.setAmount(amountFor(plan, seats, start, end));
        bill.setStatus(UNPAID);
        bill.setRemark(remark);
        return bill;
    }

    private static BigDecimal amountFor(TenantPlanView plan, int seats, LocalDate start, LocalDate end) {
        // Count whole months over the inclusive period; mid-month cycles bill once.
        long months = Math.max(1, ChronoUnit.MONTHS.between(start, end.plusDays(1)));
        BigDecimal monthly = plan.monthlyPrice()
                .add(plan.extraSeatPrice().multiply(BigDecimal.valueOf(Math.max(0, seats - plan.includedUsers()))));
        return monthly.multiply(BigDecimal.valueOf(Math.max(1, months)))
                .setScale(4, RoundingMode.HALF_UP);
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
        boolean overdue = UNPAID.equals(bill.getStatus())
                && bill.getPeriodEnd() != null && bill.getPeriodEnd().isBefore(LocalDate.now());
        return new TenantBillView(bill.getId(), bill.getTenantId(), bill.getBillNo(), bill.getPlan(),
                bill.getSeats(), bill.getPeriodStart(), bill.getPeriodEnd(), bill.getAmount(),
                bill.getStatus(), bill.getPaidAt(), bill.getNotifiedAt(), overdue,
                bill.getRemark(), bill.getCreatedAt());
    }
}
