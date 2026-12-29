package com.huagong.erp.platform.report.subscription;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.notification.service.NotificationService;
import com.huagong.erp.platform.report.subscription.mapper.ReportSubscriptionMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportSubscriptionService {

    private final ReportSubscriptionMapper mapper;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final com.huagong.erp.platform.tenant.mapper.SysTenantMapper tenantMapper;
    private final com.huagong.erp.common.scheduler.SchedulerLock schedulerLock;

    public List<ReportSubscriptionDtos.View> list() {
        LoginUser current = CurrentUser.require();
        List<ReportSubscription> rows = mapper.selectList(
                Wrappers.<ReportSubscription>lambdaQuery()
                        .eq(ReportSubscription::getOwnerId, current.id())
                        .orderByDesc(ReportSubscription::getId));
        return rows.stream().map(this::toView).toList();
    }

    @Transactional
    public Long create(ReportSubscriptionDtos.Request request) {
        validateCron(request.cronExpression());
        LoginUser current = CurrentUser.require();
        ReportSubscription entity = new ReportSubscription();
        entity.setReportCode(request.reportCode());
        entity.setTitle(request.title());
        entity.setCronExpression(request.cronExpression());
        entity.setParamsJson(json(request.params()));
        entity.setOwnerId(current.id());
        entity.setEnabled(request.enabled() == null ? 1 : request.enabled());
        mapper.insert(entity);
        return entity.getId();
    }

    @Transactional
    public void update(Long id, ReportSubscriptionDtos.Request request) {
        validateCron(request.cronExpression());
        ReportSubscription entity = requireOwned(id);
        entity.setReportCode(request.reportCode());
        entity.setTitle(request.title());
        entity.setCronExpression(request.cronExpression());
        entity.setParamsJson(json(request.params()));
        entity.setEnabled(request.enabled() == null ? 1 : request.enabled());
        mapper.updateById(entity);
    }

    @Transactional
    public void delete(Long id) {
        requireOwned(id);
        mapper.deleteById(id);
    }

    @Transactional
    public void runNow(Long id) {
        ReportSubscription entity = requireOwned(id);
        execute(entity);
    }

    @Scheduled(fixedDelay = 60_000)
    public void tick() {
        schedulerLock.tryRun("huagong:scheduler:report-subscription", java.time.Duration.ofMinutes(4), () -> {
            List<com.huagong.erp.platform.tenant.entity.SysTenant> tenants = tenantMapper.selectList(
                    Wrappers.<com.huagong.erp.platform.tenant.entity.SysTenant>lambdaQuery()
                            .eq(com.huagong.erp.platform.tenant.entity.SysTenant::getStatus, 1));
            for (com.huagong.erp.platform.tenant.entity.SysTenant tenant : tenants) {
                com.huagong.erp.common.tenant.TenantContext.set(tenant.getId());
                try {
                    tickTenant();
                } catch (Exception ex) {
                    log.warn("report subscription tick failed for tenant {}: {}",
                            tenant.getId(), ex.getMessage());
                } finally {
                    com.huagong.erp.common.tenant.TenantContext.clear();
                }
            }
            return tenants.size();
        });
    }

    private void tickTenant() {
        LocalDateTime now = LocalDateTime.now();
        List<ReportSubscription> due = mapper.selectList(
                Wrappers.<ReportSubscription>lambdaQuery()
                        .eq(ReportSubscription::getEnabled, 1));
        for (ReportSubscription subscription : due) {
            try {
                CronExpression cron = CronExpression.parse(subscription.getCronExpression());
                LocalDateTime base = subscription.getLastRunAt() == null
                        ? now.minusMinutes(1) : subscription.getLastRunAt();
                LocalDateTime next = cron.next(base);
                if (next != null && !next.isAfter(now)) {
                    execute(subscription);
                }
            } catch (Exception ex) {
                log.warn("report subscription {} failed: {}", subscription.getId(), ex.getMessage());
            }
        }
    }

    @Transactional
    protected void execute(ReportSubscription subscription) {
        subscription.setLastRunAt(LocalDateTime.now());
        mapper.updateById(subscription);
        notificationService.pushReportReady(subscription.getId(), subscription.getTitle(),
                "报表订阅「" + subscription.getTitle() + "」已生成，请到报表中心查看。",
                subscription.getOwnerId());
    }

    private ReportSubscription requireOwned(Long id) {
        LoginUser current = CurrentUser.require();
        ReportSubscription entity = mapper.selectById(id);
        if (entity == null || !Objects.equals(entity.getOwnerId(), current.id())) {
            throw BizException.notFound("报表订阅不存在");
        }
        return entity;
    }

    private void validateCron(String expression) {
        try {
            CronExpression.parse(expression);
        } catch (IllegalArgumentException ex) {
            throw BizException.badRequest("Cron 表达式不合法");
        }
    }

    private String json(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(params);
        } catch (Exception ex) {
            throw BizException.badRequest("订阅参数序列化失败");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> params(String json) {
        if (!StringUtils.hasText(json)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private ReportSubscriptionDtos.View toView(ReportSubscription entity) {
        SysUser owner = userMapper.selectById(entity.getOwnerId());
        return new ReportSubscriptionDtos.View(String.valueOf(entity.getId()),
                entity.getReportCode(), entity.getTitle(), entity.getCronExpression(),
                params(entity.getParamsJson()),
                owner == null ? null : owner.getRealName(),
                entity.getEnabled() == null ? 0 : entity.getEnabled(),
                entity.getLastRunAt() == null ? null : entity.getLastRunAt().toString());
    }
}
