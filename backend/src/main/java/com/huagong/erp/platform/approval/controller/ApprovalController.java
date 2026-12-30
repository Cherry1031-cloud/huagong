package com.huagong.erp.platform.approval.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.approval.dto.ApprovalInstanceView;
import com.huagong.erp.platform.approval.dto.ApprovalQuery;
import com.huagong.erp.platform.approval.dto.ApproveRequest;
import com.huagong.erp.platform.approval.dto.BatchApproveRequest;
import com.huagong.erp.platform.approval.service.ApprovalService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/approvals")
@RequiredArgsConstructor
public class ApprovalController {

    private final ApprovalService approvalService;
    private final com.huagong.erp.platform.approval.service.ApprovalWithdrawService withdrawService;
    private final com.huagong.erp.platform.file.service.FileService fileService;

    @GetMapping
    @RequiresPermission("approval:query")
    public Result<PageResult<ApprovalInstanceView>> page(@Valid ApprovalQuery query) {
        return Result.success(approvalService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("approval:query")
    public Result<ApprovalInstanceView> view(@PathVariable Long id) {
        return Result.success(approvalService.view(id));
    }

    @GetMapping("/{id}/attachments")
    @RequiresPermission("approval:query")
    public Result<java.util.List<com.huagong.erp.platform.file.dto.AttachmentView>> attachments(@PathVariable Long id) {
        var instance = approvalService.requireVisibleEntity(id);
        return Result.success(fileService.attachmentsForApproval(
                instance.getId(), instance.getBizType(), instance.getBizId()));
    }

    @PostMapping("/{id}/approve")
    @AuditLog(module = "approval", action = "approve")
    @RequiresPermission("approval:act")
    public Result<Void> approve(@PathVariable Long id, @Valid @RequestBody ApproveRequest request) {
        approvalService.approve(id, request.comment());
        return Result.success();
    }

    @PostMapping("/{id}/reject")
    @AuditLog(module = "approval", action = "reject")
    @RequiresPermission("approval:act")
    public Result<Void> reject(@PathVariable Long id, @Valid @RequestBody ApproveRequest request) {
        approvalService.reject(id, request.comment());
        return Result.success();
    }

    @PostMapping("/batch-decide")
    @AuditLog(module = "approval", action = "batch-decide")
    @RequiresPermission("approval:act")
    public Result<Integer> batchDecide(@Valid @RequestBody BatchApproveRequest request) {
        return Result.success(approvalService.batchDecide(
                request.ids(), Boolean.TRUE.equals(request.approve()), request.comment()));
    }

    /** Withdraw an own pending approval; routes back through the owning business module. */
    @PostMapping("/{id}/withdraw")
    @AuditLog(module = "approval", action = "withdraw")
    @RequiresPermission("approval:query")
    public Result<Void> withdraw(@PathVariable Long id) {
        withdrawService.withdraw(id);
        return Result.success();
    }
}
