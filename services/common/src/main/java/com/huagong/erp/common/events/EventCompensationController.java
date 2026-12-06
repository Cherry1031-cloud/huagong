package com.huagong.erp.common.events;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.ErrorCodes;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.web.InternalTokenGuard;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Internal operations queue for failed event consumption. */
@RestController
@RequestMapping("/internal/compensations")
public class EventCompensationController {

    private final EventCompensationService service;
    private final InternalTokenGuard tokenGuard;

    public EventCompensationController(EventCompensationService service,
                                       InternalTokenGuard tokenGuard) {
        this.service = service;
        this.tokenGuard = tokenGuard;
    }

    @GetMapping
    public ResponseEntity<ApiResult<PageResult<EventCompensationService.EventCompensationView>>>
            list(@RequestParam(required = false) String status,
                 @RequestParam(defaultValue = "1") int page,
                 @RequestParam(defaultValue = "20") int size,
                 @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResult.fail(ErrorCodes.UNAUTHORIZED, "内部令牌无效"));
        }
        return ResponseEntity.ok(ApiResult.success(service.list(status, page, size)));
    }

    @PostMapping("/{id}/resolve")
    public ResponseEntity<ApiResult<Boolean>> resolve(
            @PathVariable long id,
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!tokenGuard.isValid(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResult.fail(ErrorCodes.UNAUTHORIZED, "内部令牌无效"));
        }
        return ResponseEntity.ok(ApiResult.success(service.resolveManual(id)));
    }
}
