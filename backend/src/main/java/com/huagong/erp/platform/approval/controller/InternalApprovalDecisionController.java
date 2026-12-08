package com.huagong.erp.platform.approval.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.approval.event.ApprovalDecidedEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives final decisions from the standalone approval service and republishes
 * them as the monolith's internal event, so business documents can transition.
 */
@RestController
@RequestMapping("/internal/approval")
public class InternalApprovalDecisionController {

    private final ApplicationEventPublisher publisher;
    private final String callbackToken;

    public InternalApprovalDecisionController(
            ApplicationEventPublisher publisher,
            @Value("${app.approval.callback-token:}") String callbackToken) {
        this.publisher = publisher;
        this.callbackToken = callbackToken;
    }

    @PostMapping("/decisions")
    public ResponseEntity<Result<Void>> decide(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestHeader(value = "X-Tenant-Id", required = false) Long tenantId,
            @RequestBody DecisionRequest request) {
        if (!StringUtils.hasText(callbackToken) || !callbackToken.equals(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.fail("A0403", "内部令牌无效"));
        }
        TenantContext.set(tenantId == null ? TenantContext.DEFAULT_TENANT_ID : tenantId);
        try {
            publisher.publishEvent(new ApprovalDecidedEvent(request.bizType(), request.bizId(),
                    request.approved(), request.comment(), request.payload()));
            return ResponseEntity.ok(Result.success());
        } finally {
            TenantContext.clear();
        }
    }

    public record DecisionRequest(String bizType, Long bizId, boolean approved,
                                  String comment, String payload) {
    }
}
