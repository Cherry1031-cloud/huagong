package com.huagong.erp.approval;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class HttpApprovalDecisionNotifier implements ApprovalDecisionNotifier {

    private static final Logger log = LoggerFactory.getLogger(HttpApprovalDecisionNotifier.class);

    private final RestClient rest = RestClient.builder().build();
    private final String callbackUrl;
    private final String internalToken;

    public HttpApprovalDecisionNotifier(
            @Value("${approval.callback-url:}") String callbackUrl,
            @Value("${service.internal-token:change-me-internal-token}") String internalToken) {
        this.callbackUrl = callbackUrl == null ? "" : callbackUrl.replaceAll("/+$", "");
        this.internalToken = internalToken;
    }

    @Override
    public boolean decision(long tenantId, long instanceId, String bizType, Long bizId,
                            boolean approved, String comment, String payload) {
        if (!StringUtils.hasText(callbackUrl)) {
            return true;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("bizType", bizType);
        body.put("bizId", bizId);
        body.put("instanceId", instanceId);
        body.put("approved", approved);
        body.put("comment", comment);
        body.put("payload", payload);
        try {
            rest.post()
                    .uri(callbackUrl + "/internal/approval/decisions")
                    .header("X-Internal-Token", internalToken)
                    .header("X-Tenant-Id", String.valueOf(tenantId))
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RuntimeException ex) {
            log.error("approval decision callback failed: bizType={} bizId={} approved={}: {}",
                    bizType, bizId, approved, ex.getMessage());
            return false;
        }
    }
}
