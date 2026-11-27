package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.tenant.dto.PaymentOrderView;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import com.huagong.erp.platform.tenant.entity.SysTenantPaymentOrder;
import com.huagong.erp.platform.tenant.mapper.SysTenantBillMapper;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import com.huagong.erp.platform.tenant.mapper.SysTenantPaymentOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantPaymentService {

    private final SysTenantPaymentOrderMapper orderMapper;
    private final SysTenantBillMapper billMapper;
    private final SysTenantMapper tenantMapper;
    private final ObjectProvider<PaymentGateway> gatewayProvider;

    @Transactional
    public PaymentOrderView createForBill(Long billId) {
        if (!CurrentUser.require().roles().contains("R_SUPER")) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有租户管理员可以发起在线支付");
        }
        SysTenantBill bill = billMapper.selectById(billId);
        if (bill == null) {
            throw BizException.notFound("账单不存在");
        }
        boolean platform = TenantContext.getOrDefault() == TenantContext.DEFAULT_TENANT_ID;
        if (!platform && !bill.getTenantId().equals(TenantContext.getOrDefault())) {
            throw BizException.notFound("账单不存在");
        }
        if (!TenantBillingService.UNPAID.equals(bill.getStatus())) {
            throw BizException.conflict("只有未支付账单可以发起支付");
        }
        SysTenantPaymentOrder existing = orderMapper.selectOne(
                Wrappers.<SysTenantPaymentOrder>lambdaQuery()
                        .eq(SysTenantPaymentOrder::getBillId, billId)
                        .eq(SysTenantPaymentOrder::getStatus, SysTenantPaymentOrder.STATUS_PENDING)
                        .ge(SysTenantPaymentOrder::getCreatedAt, LocalDateTime.now().minusMinutes(30))
                        .orderByDesc(SysTenantPaymentOrder::getId)
                        .last("limit 1"));
        if (existing != null) {
            return view(existing);
        }
        SysTenant tenant = tenantMapper.selectById(bill.getTenantId());
        PaymentGateway gateway = requireGateway();

        SysTenantPaymentOrder order = new SysTenantPaymentOrder();
        order.setTenantId(bill.getTenantId());
        order.setBillId(bill.getId());
        order.setOrderNo("PAY" + bill.getTenantId() + System.currentTimeMillis()
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000)));
        order.setChannel(gateway.channel());
        order.setAmount(bill.getAmount());
        order.setStatus(SysTenantPaymentOrder.STATUS_PENDING);
        order.setPayUrl(gateway.createPayUrl(order,
                (tenant == null ? "租户" : tenant.getName()) + " 账单 " + bill.getBillNo()));
        orderMapper.insert(order);
        return view(order);
    }

    /**
     * Provider callback. Signature covers orderNo|tradeNo|amount; amount and
     * order ownership are re-checked before extending the subscription.
     */
    @Transactional
    public void handleCallback(String channel, String orderNo, String tradeNo,
                               String amount, String signature, String payload) {
        PaymentGateway gateway = requireGateway();
        if (!gateway.channel().equalsIgnoreCase(channel)) {
            throw BizException.badRequest("支付渠道不匹配");
        }
        if (!gateway.verifyCallback(orderNo, tradeNo, amount, signature)) {
            throw new BizException(ErrorCode.FORBIDDEN, "支付回调签名不正确");
        }
        SysTenantPaymentOrder order = orderMapper.selectOne(
                Wrappers.<SysTenantPaymentOrder>lambdaQuery()
                        .eq(SysTenantPaymentOrder::getOrderNo, orderNo)
                        .last("limit 1"));
        if (order == null) {
            throw BizException.notFound("支付订单不存在");
        }
        BigDecimal paid = new BigDecimal(amount);
        if (paid.compareTo(order.getAmount()) != 0) {
            throw BizException.badRequest("支付金额与订单不一致");
        }
        if (markPaid(order, tradeNo, payload)) {
            log.info("tenant payment succeeded: orderNo={}, channel={}", orderNo, channel);
        }
    }

    /**
     * Called by the auto-charge scheduler after a successful off-session
     * charge. Idempotent when the bill has already been paid.
     */
    @Transactional
    public void completeAutoCharge(Long orderId, String tradeNo) {
        SysTenantPaymentOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw BizException.notFound("支付订单不存在");
        }
        if (markPaid(order, tradeNo, "auto-charge")) {
            log.info("tenant auto-charge succeeded: orderNo={}", order.getOrderNo());
        }
    }

    private boolean markPaid(SysTenantPaymentOrder order, String tradeNo, String payload) {
        if (SysTenantPaymentOrder.STATUS_PAID.equals(order.getStatus())) {
            return false;
        }
        order.setStatus(SysTenantPaymentOrder.STATUS_PAID);
        order.setProviderTradeNo(truncate(tradeNo, 128));
        order.setCallbackPayload(truncate(payload, 4000));
        order.setPaidAt(LocalDateTime.now());
        order.setNextAttemptAt(null);
        order.setLastError(null);
        orderMapper.updateById(order);

        SysTenantBill bill = billMapper.selectById(order.getBillId());
        if (bill != null && !TenantBillingService.PAID.equals(bill.getStatus())) {
            bill.setStatus(TenantBillingService.PAID);
            bill.setPaidAt(LocalDateTime.now());
            billMapper.updateById(bill);
            SysTenant tenant = tenantMapper.selectById(bill.getTenantId());
            if (tenant != null && (tenant.getExpireAt() == null
                    || tenant.getExpireAt().isBefore(bill.getPeriodEnd()))) {
                tenant.setExpireAt(bill.getPeriodEnd());
                tenant.setUpdatedAt(LocalDateTime.now());
                tenantMapper.updateById(tenant);
            }
        }
        return true;
    }

    private PaymentGateway requireGateway() {
        return gatewayProvider.orderedStream().findFirst()
                .orElseThrow(() -> BizException.badRequest("未配置在线支付渠道"));
    }

    private PaymentOrderView view(SysTenantPaymentOrder order) {
        return new PaymentOrderView(order.getId(), order.getBillId(), order.getOrderNo(),
                order.getChannel(), order.getAmount(), order.getStatus(), order.getPayUrl(),
                order.getPaidAt(), order.getCreatedAt());
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
