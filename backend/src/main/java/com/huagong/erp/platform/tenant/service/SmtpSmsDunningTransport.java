package com.huagong.erp.platform.tenant.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SmtpSmsDunningTransport implements DunningTransport {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ObjectMapper objectMapper;

    @Value("${app.billing.mail-from:}")
    private String mailFrom;

    @Value("${app.billing.sms-webhook:}")
    private String smsWebhook;

    @Value("${app.billing.sms-token:}")
    private String smsToken;

    @Value("${spring.mail.host:}")
    private String mailHost;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    @Override
    public boolean emailEnabled() {
        return StringUtils.hasText(mailHost) && StringUtils.hasText(mailFrom)
                && mailSenderProvider.getIfAvailable() != null;
    }

    @Override
    public boolean smsEnabled() {
        return StringUtils.hasText(smsWebhook);
    }

    @Override
    public String sendEmail(String to, String subject, String html) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            throw new DunningException("JavaMailSender unavailable", null);
        }
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
            return message.getMessageID();
        } catch (Exception ex) {
            throw new DunningException("email send failed for " + mask(to) + ": " + ex.getMessage(), ex);
        }
    }

    @Override
    public String sendSms(String phone, String content) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("phone", phone);
            body.put("content", content);
            var builder = HttpRequest.newBuilder(URI.create(smsWebhook))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(body), StandardCharsets.UTF_8));
            if (StringUtils.hasText(smsToken)) {
                builder.header("Authorization", "Bearer " + smsToken);
            }
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 300) {
                throw new DunningException("sms webhook returned " + response.statusCode(), null);
            }
            if (StringUtils.hasText(response.body())) {
                JsonNode json = objectMapper.readTree(response.body());
                JsonNode id = json.get("messageId");
                return id == null ? null : id.asText();
            }
            return null;
        } catch (DunningException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DunningException("sms send failed for " + mask(phone) + ": " + ex.getMessage(), ex);
        }
    }

    private static String mask(String value) {
        if (value == null || value.length() <= 3) {
            return "***";
        }
        return value.substring(0, 2) + "***" + value.substring(value.length() - 2);
    }
}
