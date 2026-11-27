package com.huagong.erp.platform.tenant.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.tenant.dto.DunningMessageView;
import com.huagong.erp.platform.tenant.entity.SysDunningMessage;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import com.huagong.erp.platform.tenant.mapper.SysDunningMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Tenant billing dunning outbox. Messages are persisted first, then delivered
 * by a scheduler with exponential backoff and delivery-receipt updates.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DunningNotifier {

    private final SysDunningMessageMapper messageMapper;
    private final DunningTransport transport;

    @Value("${app.billing.portal-url:}")
    private String portalUrl;

    @Value("${app.billing.dunning-max-attempts:5}")
    private int maxAttempts;

    @Value("${app.billing.dunning-initial-delay-seconds:60}")
    private long initialDelaySeconds;

    @Value("${app.billing.dunning-batch-size:50}")
    private int batchSize;

    @Transactional
    public void enqueue(SysTenant tenant, SysTenantBill bill, boolean overdue) {
        String subject = (overdue ? "【账单逾期】" : "【账单待支付】") + tenant.getName();
        String text = text(tenant, bill, overdue);
        if (transport.emailEnabled() && StringUtils.hasText(tenant.getBillingEmail())) {
            insert(tenant.getId(), bill.getId(), SysDunningMessage.CHANNEL_EMAIL,
                    tenant.getBillingEmail(), subject, html(tenant, bill, overdue));
        }
        if (transport.smsEnabled() && StringUtils.hasText(tenant.getBillingPhone())) {
            insert(tenant.getId(), bill.getId(), SysDunningMessage.CHANNEL_SMS,
                    tenant.getBillingPhone(), subject, text);
        }
    }

    /**
     * Sends due messages. Called by the scheduler; safe to run on multiple
     * instances because each row is claimed optimistically before sending.
     */
    @Transactional
    public int dispatchDue() {
        LocalDateTime now = LocalDateTime.now();
        List<SysDunningMessage> due = messageMapper.selectList(
                Wrappers.<SysDunningMessage>lambdaQuery()
                        .ne(SysDunningMessage::getStatus, SysDunningMessage.STATUS_DEAD)
                        .ne(SysDunningMessage::getStatus, SysDunningMessage.STATUS_SENT)
                        .and(w -> w.isNull(SysDunningMessage::getNextAttemptAt)
                                .or().le(SysDunningMessage::getNextAttemptAt, now))
                        .orderByAsc(SysDunningMessage::getId)
                        .last("limit " + Math.max(1, Math.min(batchSize, 200))));
        int sent = 0;
        for (SysDunningMessage message : due) {
            message.setAttempts((message.getAttempts() == null ? 0 : message.getAttempts()) + 1);
            try {
                String providerId = SysDunningMessage.CHANNEL_EMAIL.equals(message.getChannel())
                        ? transport.sendEmail(message.getRecipient(), message.getSubject(), message.getContent())
                        : transport.sendSms(message.getRecipient(), message.getContent());
                message.setStatus(SysDunningMessage.STATUS_SENT);
                message.setSentAt(LocalDateTime.now());
                message.setNextAttemptAt(null);
                message.setLastError(null);
                message.setProviderMessageId(truncate(providerId, 255));
                if (SysDunningMessage.CHANNEL_EMAIL.equals(message.getChannel())) {
                    message.setDeliveryStatus(SysDunningMessage.DELIVERY_DELIVERED);
                    message.setDeliveredAt(LocalDateTime.now());
                } else {
                    message.setDeliveryStatus(SysDunningMessage.DELIVERY_PENDING);
                }
                sent++;
            } catch (Exception ex) {
                int attempts = message.getAttempts();
                message.setLastError(truncate(ex.getMessage(), 500));
                if (attempts >= Math.max(1, maxAttempts)) {
                    message.setStatus(SysDunningMessage.STATUS_DEAD);
                    message.setNextAttemptAt(null);
                    message.setDeliveryStatus(SysDunningMessage.DELIVERY_FAILED);
                } else {
                    message.setStatus(SysDunningMessage.STATUS_PENDING);
                    long delay = Math.min(3600, Math.max(1, initialDelaySeconds) << Math.min(attempts - 1, 10));
                    message.setNextAttemptAt(LocalDateTime.now().plusSeconds(delay));
                }
                log.warn("dunning dispatch failed: channel={}, attempts={}, error={}",
                        message.getChannel(), attempts, message.getLastError());
            }
            messageMapper.updateById(message);
        }
        return sent;
    }

    public PageResult<DunningMessageView> page(Long tenantId, Long billId, PageParam query) {
        TenantAccess.requirePlatform();
        Page<SysDunningMessage> page = messageMapper.selectPage(query.toPage(),
                Wrappers.<SysDunningMessage>lambdaQuery()
                        .eq(SysDunningMessage::getTenantId, tenantId)
                        .eq(billId != null, SysDunningMessage::getBillId, billId)
                        .orderByDesc(SysDunningMessage::getId));
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * Puts a failed or dead message back into the outbox for immediate delivery.
     */
    @Transactional
    public void retry(Long messageId) {
        TenantAccess.requirePlatform();
        SysDunningMessage message = messageMapper.selectById(messageId);
        if (message == null) {
            throw BizException.notFound("催缴消息不存在");
        }
        if (SysDunningMessage.STATUS_SENT.equals(message.getStatus())) {
            throw BizException.conflict("消息已发送，无需重试");
        }
        message.setStatus(SysDunningMessage.STATUS_PENDING);
        message.setAttempts(0);
        message.setLastError(null);
        message.setNextAttemptAt(LocalDateTime.now());
        message.setDeliveryStatus(SysDunningMessage.DELIVERY_PENDING);
        messageMapper.updateById(message);
    }

    @Transactional
    public void recordReceipt(String providerMessageId, String deliveryStatus, LocalDateTime deliveredAt) {
        if (!StringUtils.hasText(providerMessageId)) {
            throw BizException.badRequest("providerMessageId 不能为空");
        }
        SysDunningMessage message = messageMapper.selectOne(Wrappers.<SysDunningMessage>lambdaQuery()
                .eq(SysDunningMessage::getProviderMessageId, providerMessageId)
                .last("limit 1"));
        if (message == null) {
            throw BizException.notFound("催缴消息不存在");
        }
        String status = SysDunningMessage.DELIVERY_DELIVERED.equals(deliveryStatus)
                ? SysDunningMessage.DELIVERY_DELIVERED : SysDunningMessage.DELIVERY_FAILED;
        message.setDeliveryStatus(status);
        message.setDeliveredAt(deliveredAt == null ? LocalDateTime.now() : deliveredAt);
        messageMapper.updateById(message);
    }

    private void insert(Long tenantId, Long billId, String channel,
                        String recipient, String subject, String content) {
        SysDunningMessage message = new SysDunningMessage();
        message.setTenantId(tenantId);
        message.setBillId(billId);
        message.setChannel(channel);
        message.setRecipient(recipient);
        message.setSubject(subject);
        message.setContent(content);
        message.setStatus(SysDunningMessage.STATUS_PENDING);
        message.setAttempts(0);
        message.setDeliveryStatus(SysDunningMessage.DELIVERY_PENDING);
        message.setNextAttemptAt(LocalDateTime.now());
        messageMapper.insert(message);
    }

    private DunningMessageView toView(SysDunningMessage message) {
        return new DunningMessageView(message.getId(), message.getBillId(), message.getChannel(),
                message.getRecipient(), message.getStatus(), message.getAttempts(),
                message.getDeliveryStatus(), message.getLastError(), message.getNextAttemptAt(),
                message.getSentAt(), message.getCreatedAt());
    }

    String html(SysTenant tenant, SysTenantBill bill, boolean overdue) {
        String color = StringUtils.hasText(tenant.getThemeColor()) ? tenant.getThemeColor() : "#13a8a8";
        String logo = StringUtils.hasText(tenant.getLogoUrl()) && tenant.getLogoUrl().startsWith("http")
                ? "<img src=\"" + escape(tenant.getLogoUrl()) + "\" alt=\"logo\" style=\"height:40px\" />"
                : "";
        String amount = (bill.getAmount() == null ? BigDecimal.ZERO : bill.getAmount()).toPlainString();
        String action = StringUtils.hasText(portalUrl)
                ? "<p><a href=\"" + escape(portalUrl) + "\" style=\"background:" + escape(color)
                + ";color:#fff;padding:10px 18px;border-radius:6px;text-decoration:none\">登录系统处理</a></p>"
                : "";
        return """
                <div style="font-family:Arial,'Microsoft YaHei',sans-serif;color:#333;line-height:1.7">
                  %s
                  <h2 style="color:%s;margin:12px 0">%s</h2>
                  <p>%s 的账单 <strong>%s</strong> 需要处理。</p>
                  <table style="border-collapse:collapse">
                    <tr><td style="padding:4px 16px 4px 0;color:#888">账期</td><td>%s ~ %s</td></tr>
                    <tr><td style="padding:4px 16px 4px 0;color:#888">套餐</td><td>%s / %d 人</td></tr>
                    <tr><td style="padding:4px 16px 4px 0;color:#888">金额</td><td>¥%s</td></tr>
                    <tr><td style="padding:4px 16px 4px 0;color:#888">状态</td><td>%s</td></tr>
                  </table>
                  %s
                </div>
                """.formatted(logo, escape(color), overdue ? "账单已逾期" : "账单待支付",
                escape(tenant.getName()), escape(bill.getBillNo()),
                bill.getPeriodStart(), bill.getPeriodEnd(), escape(bill.getPlan()), bill.getSeats(),
                amount, overdue ? "已逾期" : "待支付", action);
    }

    String text(SysTenant tenant, SysTenantBill bill, boolean overdue) {
        return tenant.getName() + " 账单 " + bill.getBillNo() + "，账期 " + bill.getPeriodStart()
                + " ~ " + bill.getPeriodEnd() + "，金额 ¥" + bill.getAmount()
                + (overdue ? "，已逾期，请尽快处理。" : "，请及时支付。");
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
