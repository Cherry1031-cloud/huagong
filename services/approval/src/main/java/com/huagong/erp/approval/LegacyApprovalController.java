package com.huagong.erp.approval;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Monolith-compatible approval instance list/actions used by the existing pages. */
@RestController
@RequestMapping("/api/v1/approvals")
public class LegacyApprovalController {

    private final ApprovalService service;

    public LegacyApprovalController(ApprovalService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<PageResult<ApprovalDtos.LegacyInstanceView>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String status) {
        ApprovalQuery query = new ApprovalQuery();
        query.setPage(current);
        query.setSize(size);
        query.setKeyword(keyword);
        query.setBizType(bizType);
        query.setStatus(status);
        return ApiResult.success(service.legacyInstances(query));
    }

    @GetMapping("/{id}")
    public ApiResult<ApprovalDtos.LegacyInstanceView> view(@PathVariable long id) {
        return ApiResult.success(service.legacyInstance(id));
    }

    @PostMapping("/{id}/approve")
    public ApiResult<Void> approve(@PathVariable long id,
                                   @RequestBody(required = false) ApprovalDtos.ActionRequest request) {
        service.legacyApprove(id, request == null ? null : request.comment());
        return ApiResult.success();
    }

    @PostMapping("/{id}/reject")
    public ApiResult<Void> reject(@PathVariable long id,
                                  @RequestBody(required = false) ApprovalDtos.ActionRequest request) {
        service.legacyReject(id, request == null ? null : request.comment());
        return ApiResult.success();
    }

    @PostMapping("/batch-decide")
    public ApiResult<Integer> batchDecide(
            @Valid @RequestBody ApprovalDtos.BatchRequest request) {
        return ApiResult.success(service.legacyBatchDecide(request.ids(),
                Boolean.TRUE.equals(request.approve()), request.comment()));
    }
}
