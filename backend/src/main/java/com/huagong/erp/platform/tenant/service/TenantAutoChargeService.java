package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import com.huagong.erp.platform.tenant.entity.SysTenantPaymentOrder;
import com.huagong.erp.platform.tenant.mapper.SysTenantBillMapper;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import com.huagong.erp.platform.tenant.mapper.SysTenantPaymentOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Off-session charging for tenants with auto-charge enabled. Orders are
 * idempotent per bill: one auto-charge order is retried with backoff instead of
 * creating a new one on every run. A Redis lock keeps multiple instances from
 * charging the same bills concurrently.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantAutoChargeService {

    private static final String LOCK_KEY = "huagong:payment:auto-charge:lock";

    private final SysTenantMapper tenantMapper;
    private final SysTenantBillMapper billMapper;
    private final SysTenantPaymentOrderMapper orderMapper;
    private final TenantPaymentService paymentService;
    private final ObjectProvider<PaymentGateway> gatewayProvider;
    private final StringRedisTemplate redisTemplate;

    @Value("${app.payment.auto-charge-max-attempts:3}")
    private int maxAttempts;

    @Value("${app.payment.auto-charge-batch-size:20}")
    private int batchSize;

    public int chargeDue() {
        PaymentGateway gateway = gatewayProvider.orderedStream().findFirst().orElse(null);
        if (gateway == null) {
            return 0;
        }
        String token = UUID.randomUUID().toString();
        Boolean acquired;
        try {
            acquired = redisTemplate.opsForValue()
                    .setIfAbsent(LOCK_KEY, token, Duration.ofMinutes(10));
        } catch (Exception ex) {
            log.warn("auto-charge lock unavailable: {}", ex.getMessage());
            return 0;
        }
        if (!Boolean.TRUE.equals(acquired)) {
            return 0;
        }
        try {
            return chargeBills(gateway);
        } finally {
            try {
                if (token.equals(redisTemplate.opsForValue().get(LOCK_KEY))) {
                    redisTemplate.delete(LOCK_KEY);
                }
            } catch (Exception ex) {
                log.warn("failed to release auto-charge lock: {}", ex.getMessage());
            }
        }
    }

    private int chargeBills(PaymentGateway gateway) {
        List<SysTenant> tenants = tenantMapper.selectList(Wrappers.<SysTenant>lambdaQuery()
                .eq(SysTenant::getStatus, 1)
                .eq(SysTenant::getAutoCharge, 1)
                .isNotNull(SysTenant::getPaymentCustomerId));
        if (tenants.isEmpty()) {
            return 0;
        }
        Map<Long, SysTenant> tenantById = tenants.stream()
                .collect(Collectors.toMap(SysTenant::getId, Function.identity(), (a, b) -> a));
        List<SysTenantBill> bills = billMapper.selectList(Wrappers.<SysTenantBill>lambdaQuery()
                .in(SysTenantBill::getTenantId, tenantById.keySet())
                .eq(SysTenantBill::getStatus, TenantBillingService.UNPAID)
                .orderByAsc(SysTenantBill::getId)
                .last("limit " + Math.max(1, Math.min(batchSize, 100))));
        int charged = 0;
        for (SysTenantBill bill : bills) {
            SysTenant tenant = tenantById.get(bill.getTenantId());
            if (tenant == null || !StringUtils.hasText(tenant.getPaymentCustomerId())) {
                continue;
            }
            try {
                if (chargeBill(bill, tenant, gateway)) {
                    charged++;
                }
            } catch (Exception ex) {
                log.warn("auto-charge failed: billId={}, error={}", bill.getId(), ex.getMessage());
            }
        }
        return charged;
    }

    private boolean chargeBill(SysTenantBill bill, SysTenant tenant, PaymentGateway gateway) {
        LocalDateTime now = LocalDateTime.now();
        SysTenantPaymentOrder order = latestAutoOrder(bill.getId());
        if (order != null) {
            int attempts = order.getAttempts() == null ? 0 : order.getAttempts();
            if (SysTenantPaymentOrder.STATUS_PAID.equals(order.getStatus())
                    || SysTenantPaymentOrder.STATUS_CANCELLED.equals(order.getStatus())
                    || attempts >= Math.max(1, maxAttempts)
                    || SysTenantPaymentOrder.STATUS_FAILED.equals(order.getStatus())
                    || (order.getNextAttemptAt() != null && order.getNextAttemptAt().isAfter(now))) {
                return false;
            }
        } else {
            order = newAutoOrder(bill, tenant, gateway);
        }

        String subject = tenant.getName() + " 自动扣款 " + bill.getBillNo();
        ChargeResult result;
        try {
            result = gateway.charge(order, subject, tenant.getPaymentCustomerId());
        } catch (Exception ex) {
            result = ChargeResult.failed(ex.getMessage());
        }

        int attempts = (order.getAttempts() == null ? 0 : order.getAttempts()) + 1;
        order.setAttempts(attempts);
        if (ChargeResult.SUCCESS.equals(result.status())) {
            order.setLastError(null);
            order.setNextAttemptAt(null);
            orderMapper.updateById(order);
            paymentService.completeAutoCharge(order.getId(), result.tradeNo());
            return true;
        }
        if (ChargeResult.PENDING.equals(result.status())) {
            order.setStatus(SysTenantPaymentOrder.STATUS_PENDING);
            order.setProviderTradeNo(truncate(result.tradeNo(), 128));
            order.setLastError(null);
            order.setNextAttemptAt(now.plusMinutes(30));
            orderMapper.updateById(order);
            return false;
        }

        order.setLastError(truncate(result.message(), 500));
        if (attempts >= Math.max(1, maxAttempts)) {
            order.setStatus(SysTenantPaymentOrder.STATUS_FAILED);
            order.setNextAttemptAt(null);
            log.warn("auto-charge gave up: billId={}, attempts={}, error={}",
                    bill.getId(), attempts, result.message());
        } else {
            order.setStatus(SysTenantPaymentOrder.STATUS_PENDING);
            long delayMinutes = Math.min(360, 15L << Math.min(attempts - 1, 5));
            order.setNextAttemptAt(now.plusMinutes(delayMinutes));
            log.warn("auto-charge retry scheduled: billId={}, attempts={}, error={}",
                    bill.getId(), attempts, result.message());
        }
        orderMapper.updateById(order);
        return false;
    }

    private SysTenantPaymentOrder latestAutoOrder(Long billId) {
        return orderMapper.selectOne(Wrappers.<SysTenantPaymentOrder>lambdaQuery()
                .eq(SysTenantPaymentOrder::getBillId, billId)
                .eq(SysTenantPaymentOrder::getAutoCharge, 1)
                .orderByDesc(SysTenantPaymentOrder::getId)
                .last("limit 1"));
    }

    private SysTenantPaymentOrder newAutoOrder(SysTenantBill bill, SysTenant tenant,
                                               PaymentGateway gateway) {
        SysTenantPaymentOrder order = new SysTenantPaymentOrder();
        order.setTenantId(tenant.getId());
        order.setBillId(bill.getId());
        order.setOrderNo("AUTO" + tenant.getId() + System.currentTimeMillis()
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000)));
        order.setChannel(gateway.channel());
        order.setAmount(bill.getAmount());
        order.setStatus(SysTenantPaymentOrder.STATUS_PENDING);
        order.setAutoCharge(1);
        order.setAttempts(0);
        order.setNextAttemptAt(LocalDateTime.now());
        orderMapper.insert(order);
        return order;
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
