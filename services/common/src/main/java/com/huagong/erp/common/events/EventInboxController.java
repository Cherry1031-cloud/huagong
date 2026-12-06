package com.huagong.erp.common.events;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.ErrorCodes;
import com.huagong.erp.common.web.InternalTokenGuard;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal cross-service event endpoint. Tenant identity is supplied by the
 * publisher in headers; the body is deduplicated by (tenant, source service,
 * event id).
 */
@RestController
@RequestMapping("/internal/events")
public class EventInboxController {

    private final EventInboxService inbox;
    private final InternalTokenGuard tokenGuard;

    public EventInboxController(EventInboxService inbox, InternalTokenGuard tokenGuard) {
        this.inbox = inbox;
        this.tokenGuard = tokenGuard;
    }

    @PostMapping
    public ResponseEntity<ApiResult<Boolean>> receive(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @Valid @RequestBody EventEnvelope event) {
        if (!tokenGuard.isValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResult.fail(ErrorCodes.UNAUTHORIZED, "内部令牌无效"));
        }
        return ResponseEntity.ok(ApiResult.success(inbox.handle(event)));
    }
}
