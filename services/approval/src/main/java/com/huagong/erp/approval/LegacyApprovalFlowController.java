package com.huagong.erp.approval;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Monolith-compatible approval flow CRUD used by the existing designer page. */
@RestController
@RequestMapping("/api/v1/approval-flows")
public class LegacyApprovalFlowController {

    private final ApprovalService service;

    public LegacyApprovalFlowController(ApprovalService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<PageResult<ApprovalDtos.LegacyFlowView>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword) {
        ApprovalQuery query = new ApprovalQuery();
        query.setPage(current);
        query.setSize(size);
        query.setKeyword(keyword);
        return ApiResult.success(service.legacyFlows(query));
    }

    @GetMapping("/{id}")
    public ApiResult<ApprovalDtos.LegacyFlowView> view(@PathVariable long id) {
        return ApiResult.success(service.legacyFlow(id));
    }

    @PostMapping
    public ApiResult<String> create(
            @Valid @RequestBody ApprovalDtos.LegacyFlowRequest request) {
        return ApiResult.success(String.valueOf(service.createLegacyFlow(request)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable long id,
                                  @Valid @RequestBody ApprovalDtos.LegacyFlowRequest request) {
        service.updateLegacyFlow(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable long id) {
        service.deleteLegacyFlow(id);
        return ApiResult.success();
    }
}
