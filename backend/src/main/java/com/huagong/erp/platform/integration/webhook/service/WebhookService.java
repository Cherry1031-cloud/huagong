package com.huagong.erp.platform.integration.webhook.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.integration.webhook.dto.WebhookQuery;
import com.huagong.erp.platform.integration.webhook.dto.WebhookRequest;
import com.huagong.erp.platform.integration.webhook.dto.WebhookView;
import com.huagong.erp.platform.integration.webhook.entity.SysWebhook;
import com.huagong.erp.platform.integration.webhook.mapper.SysWebhookMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    public static final String WECHAT_WORK = "WECHAT_WORK";
    public static final String DINGTALK = "DINGTALK";
    public static final String GENERIC = "GENERIC";

    private static final List<String> CHANNELS = List.of(WECHAT_WORK, DINGTALK, GENERIC);

    private final SysWebhookMapper webhookMapper;
    private final ObjectMapper objectMapper;

    /** Test-only escape hatch; production must leave this false. */
    @org.springframework.beans.factory.annotation.Value("${app.webhook.allow-private:false}")
    private boolean allowPrivate;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public PageResult<WebhookView> page(WebhookQuery query) {
        var wrapper = Wrappers.<SysWebhook>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysWebhook::getName, keyword)
                    .or().like(SysWebhook::getWebhookUrl, keyword));
        }
        if (query.getEnabled() != null) {
            wrapper.eq(SysWebhook::getEnabled, query.getEnabled());
        }
        wrapper.orderByDesc(SysWebhook::getId);
        Page<SysWebhook> page = webhookMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(page.getRecords().stream().map(this::toView).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional
    public Long create(WebhookRequest request) {
        validate(request);
        SysWebhook webhook = new SysWebhook();
        apply(webhook, request);
        webhookMapper.insert(webhook);
        return webhook.getId();
    }

    @Transactional
    public void update(Long id, WebhookRequest request) {
        SysWebhook webhook = require(id);
        validate(request);
        apply(webhook, request);
        webhookMapper.updateById(webhook);
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        webhookMapper.deleteById(id);
    }

    @Transactional
    public void test(Long id) {
        SysWebhook webhook = require(id);
        try {
            send(webhook, "TEST", "山东宇硕化工有限公司 测试消息",
                    "这是一条来自山东宇硕化工有限公司 的测试通知，收到即表示 Webhook 配置成功。");
        } catch (Exception e) {
            throw BizException.badRequest("Webhook 发送失败：" + e.getMessage());
        }
    }

    /**
     * 向订阅了该事件的所有启用 Webhook 推送消息，单点失败不影响其他渠道。
     */
    public void notify(String event, String title, String content) {
        List<SysWebhook> webhooks = webhookMapper.selectList(Wrappers.<SysWebhook>lambdaQuery()
                .eq(SysWebhook::getEnabled, 1));
        for (SysWebhook webhook : webhooks) {
            if (!subscribed(webhook.getEvents(), event)) {
                continue;
            }
            boolean delivered = false;
            for (int attempt = 1; attempt <= 3 && !delivered; attempt++) {
                try {
                    send(webhook, event, title, content);
                    delivered = true;
                } catch (Exception e) {
                    if (attempt == 3) {
                        log.warn("webhook send failed after {} attempts: id={}, channel={}, error={}",
                                attempt, webhook.getId(), webhook.getChannel(), e.getMessage());
                    } else {
                        log.info("webhook retry {}/3: id={}, error={}",
                                attempt, webhook.getId(), e.getMessage());
                        try {
                            Thread.sleep(200L * attempt);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            }
        }
    }

    private boolean subscribed(String events, String event) {
        if (!StringUtils.hasText(events)) {
            return "APPROVAL_PENDING".equals(event);
        }
        return Arrays.stream(events.split(","))
                .map(String::trim)
                .anyMatch(item -> "ALL".equalsIgnoreCase(item) || item.equalsIgnoreCase(event));
    }

    private void send(SysWebhook webhook, String event, String title, String content) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        if (WECHAT_WORK.equals(webhook.getChannel()) || DINGTALK.equals(webhook.getChannel())) {
            body.put("msgtype", "text");
            body.put("text", Map.of("content", title + "\n" + content));
        } else {
            body.put("event", event);
            body.put("title", title);
            body.put("content", content);
            body.put("timestamp", System.currentTimeMillis());
        }
        String json = objectMapper.writeValueAsString(body);
        String url = signedUrl(webhook);
        assertSafeUrl(url);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
    }

    private String signedUrl(SysWebhook webhook) throws Exception {
        String url = webhook.getWebhookUrl();
        if (!DINGTALK.equals(webhook.getChannel()) || !StringUtils.hasText(webhook.getSecret())) {
            return url;
        }
        long timestamp = System.currentTimeMillis();
        String stringToSign = timestamp + "\n" + webhook.getSecret();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhook.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] raw = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        String sign = URLEncoder.encode(Base64.getEncoder().encodeToString(raw), StandardCharsets.UTF_8);
        return url + (url.contains("?") ? "&" : "?") + "timestamp=" + timestamp + "&sign=" + sign;
    }

    private void validate(WebhookRequest request) {
        if (!CHANNELS.contains(request.channel())) {
            throw BizException.badRequest("Webhook 渠道不合法");
        }
        String url = request.webhookUrl().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw BizException.badRequest("Webhook 地址必须以 http:// 或 https:// 开头");
        }
        assertSafeUrl(url);
    }

    /**
     * SSRF guard: reject loopback, link-local (cloud metadata), private and
     * unique-local addresses, including hostnames resolving to them.
     */
    private void assertSafeUrl(String url) {
        if (allowPrivate) {
            return;
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw BizException.badRequest("Webhook 地址不合法");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw BizException.badRequest("Webhook 地址缺少主机名");
        }
        String lower = host.toLowerCase(java.util.Locale.ROOT);
        if (lower.equals("localhost") || lower.endsWith(".localhost")
                || lower.endsWith(".local") || lower.endsWith(".internal")) {
            throw BizException.badRequest("Webhook 不允许指向内网地址");
        }
        java.net.InetAddress[] addresses;
        try {
            addresses = java.net.InetAddress.getAllByName(host);
        } catch (java.net.UnknownHostException ex) {
            throw BizException.badRequest("Webhook 主机无法解析");
        }
        for (java.net.InetAddress address : addresses) {
            if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                    || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                    || address.isMulticastAddress()) {
                throw BizException.badRequest("Webhook 不允许指向内网或云元数据地址");
            }
            byte[] bytes = address.getAddress();
            if (bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC) {
                throw BizException.badRequest("Webhook 不允许指向内网地址");
            }
        }
    }

    private void apply(SysWebhook webhook, WebhookRequest request) {
        webhook.setName(request.name());
        webhook.setChannel(request.channel());
        webhook.setWebhookUrl(request.webhookUrl().trim());
        webhook.setSecret(request.secret());
        webhook.setEvents(StringUtils.hasText(request.events()) ? request.events() : "APPROVAL_PENDING");
        webhook.setEnabled(request.enabled() == null ? 1 : request.enabled());
        webhook.setRemark(request.remark());
    }

    private SysWebhook require(Long id) {
        SysWebhook webhook = webhookMapper.selectById(id);
        if (webhook == null) {
            throw BizException.notFound("Webhook 配置不存在");
        }
        return webhook;
    }

    private WebhookView toView(SysWebhook webhook) {
        return new WebhookView(webhook.getId(), webhook.getName(), webhook.getChannel(),
                webhook.getWebhookUrl(), StringUtils.hasText(webhook.getSecret()),
                webhook.getEvents(), webhook.getEnabled(), webhook.getRemark(), webhook.getCreatedAt());
    }
}
