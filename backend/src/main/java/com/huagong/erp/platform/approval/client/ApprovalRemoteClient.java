package com.huagong.erp.platform.approval.client;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Calls the standalone approval service when the cutover switch is enabled.
 * The switch is off by default; the local engine remains the source of truth
 * until the decision callback is configured as well.
 */
@Component
public class ApprovalRemoteClient {

    private final RestClient rest = RestClient.builder().build();
    private final boolean enabled;
    private final String serviceUrl;

    public ApprovalRemoteClient(
            @Value("${app.approval.remote-enabled:false}") boolean enabled,
            @Value("${app.approval.remote-url:}") String serviceUrl) {
        this.enabled = enabled;
        this.serviceUrl = serviceUrl == null ? "" : serviceUrl.replaceAll("/+$", "");
    }

    public boolean enabled() {
        return enabled;
    }

    public Long start(String bizType, Long bizId, String bizNo, String title,
                      BigDecimal amount, String payload) {
        if (!StringUtils.hasText(serviceUrl)) {
            throw BizException.badRequest("审批服务地址未配置");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("bizType", bizType);
        body.put("bizId", bizId);
        body.put("bizNo", bizNo);
        body.put("title", title);
        body.put("amount", amount);
        body.put("payload", payload);
        try {
            JsonNode response = rest.post()
                    .uri(serviceUrl + "/api/v1/approval/instances/by-biz")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        headers.set("X-Tenant-Id", String.valueOf(TenantContext.getOrDefault()));
                        headers.set("X-Tenant-Isolation", "SHARED");
                        LoginUser user = CurrentUser.get();
                        if (user != null && user.id() != null) {
                            headers.set("X-User-Id", String.valueOf(user.id()));
                            headers.set("X-User-Roles", String.join(",", user.roles()));
                        }
                    })
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null || !"0000".equals(response.path("code").asText())) {
                throw BizException.conflict("审批服务返回异常："
                        + (response == null ? "空响应" : response.path("msg").asText()));
            }
            JsonNode data = response.path("data");
            if (data == null || data.isNull() || data.isMissingNode()
                    || !StringUtils.hasText(data.asText())) {
                return null;
            }
            return Long.parseLong(data.asText());
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw BizException.conflict("审批服务调用失败：" + ex.getMessage());
        }
    }
}
