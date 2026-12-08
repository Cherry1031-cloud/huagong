package com.huagong.erp.approval;

import com.huagong.erp.common.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

@Component
public class HttpRoleMemberClient implements RoleMemberClient {

    private static final Logger log = LoggerFactory.getLogger(HttpRoleMemberClient.class);

    private final RestClient rest;
    private final String identityUrl;
    private final String internalToken;

    public HttpRoleMemberClient(
            @Value("${approval.identity-url:}") String identityUrl,
            @Value("${service.internal-token:change-me-internal-token}") String internalToken) {
        this.identityUrl = identityUrl == null ? "" : identityUrl.replaceAll("/+$", "");
        this.internalToken = internalToken;
        this.rest = RestClient.builder().build();
    }

    @Override
    public List<Long> members(String roleCode) {
        if (!StringUtils.hasText(identityUrl) || !StringUtils.hasText(roleCode)) {
            return List.of();
        }
        try {
            JsonNode node = rest.get()
                    .uri(identityUrl + "/internal/identity/roles/{code}/members", roleCode)
                    .header("X-Internal-Token", internalToken)
                    .header("X-Tenant-Id", String.valueOf(TenantContext.tenantId()))
                    .retrieve()
                    .body(JsonNode.class);
            if (node == null) {
                return List.of();
            }
            List<Long> result = new ArrayList<>();
            node.path("members").forEach(member -> {
                String id = member.path("id").asText();
                if (StringUtils.hasText(id)) {
                    try {
                        result.add(Long.parseLong(id));
                    } catch (NumberFormatException ignored) {
                        // Skip malformed member ids rather than failing the whole step.
                    }
                }
            });
            return result;
        } catch (RuntimeException ex) {
            log.warn("cannot resolve role members for {}: {}", roleCode, ex.getMessage());
            return List.of();
        }
    }
}
