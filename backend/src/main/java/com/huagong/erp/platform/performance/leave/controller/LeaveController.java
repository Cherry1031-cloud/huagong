package com.huagong.erp.platform.performance.leave.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.leave.dto.LeaveQuery;
import com.huagong.erp.platform.performance.leave.dto.LeaveRequestPayload;
import com.huagong.erp.platform.performance.leave.dto.LeaveRequestView;
import com.huagong.erp.platform.performance.leave.dto.LeaveTypeView;
import com.huagong.erp.platform.performance.leave.service.LeaveService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/hr/leave")
@RequiredArgsConstructor
public class LeaveController {

    private final LeaveService leaveService;

    @GetMapping("/types")
    public Result<List<LeaveTypeView>> types(@AuthenticationPrincipal LoginUser user) {
        return Result.success(leaveService.types(requireUser(user).id()));
    }

    @GetMapping("/requests/my")
    public Result<PageResult<LeaveRequestView>> myRequests(
            @Valid PageParam query, @AuthenticationPrincipal LoginUser user) {
        return Result.success(leaveService.myRequests(requireUser(user).id(), query));
    }

    @PostMapping("/requests")
    public Result<LeaveRequestView> submit(
            @Valid @RequestBody LeaveRequestPayload body,
            @AuthenticationPrincipal LoginUser user) {
        return Result.success(leaveService.submit(requireUser(user).id(), body));
    }

    @PostMapping("/requests/{id}/cancel")
    @AuditLog(module = "leave", action = "cancel")
    public Result<Void> cancel(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        leaveService.cancel(requireUser(user).id(), id);
        return Result.success();
    }

    @GetMapping("/requests")
    @RequiresPermission("hr:leave:query")
    public Result<PageResult<LeaveRequestView>> page(@Valid LeaveQuery query) {
        return Result.success(leaveService.adminPage(query));
    }

    private static LoginUser requireUser(LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return user;
    }
}
