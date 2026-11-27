package com.huagong.erp.platform.tenant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.entity.SysTenantBill;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Billing dunning over optional SMTP and an optional generic SMS webhook.
 * Both channels are best-effort: failures are logged and never roll back a bill.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DunningNotifier {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ObjectMapper objectMapper;

    @Value("${app.billing.mail-from:}")
    private String mailFrom;

    @Value("${app.billing.portal-url:}")
    private String portalUrl;

    @Value("${app.billing.sms-webhook:}")
    private String smsWebhook;

    @Value("${app.billing.sms-token:}")
    private String smsToken;

    @Value("${spring.mail.host:}")
    private String mailHost;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public void billDue(SysTenant tenant, SysTenantBill bill, boolean overdue) {
        String subject = (overdue ? "【账单逾期】" : "【账单待支付】") + tenant.getName();
        String text = text(tenant, bill, overdue);
        sendEmail(tenant.getBillingEmail(), subject, html(tenant, bill, overdue));
        sendSms(tenant.getBillingPhone(), text);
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

    private void sendEmail(String to, String subject, String html) {
        if (!StringUtils.hasText(to) || !StringUtils.hasText(mailHost) || !StringUtils.hasText(mailFrom)) {
            log.debug("billing email skipped: missing recipient or SMTP config");
            return;
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("billing email skipped: JavaMailSender unavailable");
            return;
        }
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
        } catch (Exception ex) {
            log.warn("billing email failed for tenant {}: {}", maskRecipient(to), ex.getMessage());
        }
    }

    private void sendSms(String phone, String content) {
        if (!StringUtils.hasText(phone) || !StringUtils.hasText(smsWebhook)) {
            return;
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("phone", phone);
            body.put("content", content);
            String json = objectMapper.writeValueAsString(body);
            var builder = HttpRequest.newBuilder(URI.create(smsWebhook))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
            if (StringUtils.hasText(smsToken)) {
                builder.header("Authorization", "Bearer " + smsToken);
            }
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 300) {
                log.warn("billing sms webhook returned {}", response.statusCode());
            }
        } catch (Exception ex) {
            log.warn("billing sms failed: {}", ex.getMessage());
        }
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String maskRecipient(String value) {
        if (value == null || value.length() <= 3) {
            return "***";
        }
        return value.substring(0, 2) + "***" + value.substring(value.length() - 2);
    }
}
