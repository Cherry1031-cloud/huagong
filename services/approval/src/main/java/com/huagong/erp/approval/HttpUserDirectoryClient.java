package com.huagong.erp.approval;

import com.huagong.erp.common.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class HttpUserDirectoryClient implements UserDirectoryClient {

    private static final Logger log = LoggerFactory.getLogger(HttpUserDirectoryClient.class);

    private final RestClient rest;
    private final String identityUrl;
    private final String internalToken;

    public HttpUserDirectoryClient(
            @Value("${approval.identity-url:}") String identityUrl,
            @Value("${service.internal-token:change-me-internal-token}") String internalToken) {
        this.identityUrl = identityUrl == null ? "" : identityUrl.replaceAll("/+$", "");
        this.internalToken = internalToken;
        this.rest = RestClient.builder().build();
    }

    @Override
    public Map<String, String> names(List<Long> userIds) {
        Map<String, String> result = new LinkedHashMap<>();
        if (!StringUtils.hasText(identityUrl) || userIds == null || userIds.isEmpty()) {
            return result;
        }
        String ids = String.join(",", userIds.stream().filter(java.util.Objects::nonNull)
                .distinct().map(String::valueOf).toList());
        if (ids.isEmpty()) {
            return result;
        }
        try {
            JsonNode node = rest.get()
                    .uri(identityUrl + "/internal/identity/users?ids={ids}", ids)
                    .header("X-Internal-Token", internalToken)
                    .header("X-Tenant-Id", String.valueOf(TenantContext.tenantId()))
                    .retrieve()
                    .body(JsonNode.class);
            if (node != null) {
                node.path("users").forEach(user -> {
                    String id = user.path("id").asText();
                    if (StringUtils.hasText(id)) {
                        result.put(id, user.path("name").asText());
                    }
                });
            }
        } catch (RuntimeException ex) {
            log.warn("cannot resolve user names: {}", ex.getMessage());
        }
        return result;
    }
}
