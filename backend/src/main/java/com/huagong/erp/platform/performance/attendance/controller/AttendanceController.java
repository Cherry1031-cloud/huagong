package com.huagong.erp.platform.performance.attendance.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceQuery;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceView;
import com.huagong.erp.platform.performance.attendance.service.AttendanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/hr/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @GetMapping
    @RequiresPermission("hr:attendance:query")
    public Result<PageResult<AttendanceView>> page(@Valid AttendanceQuery query) {
        return Result.success(attendanceService.page(query));
    }

    @PostMapping
    @AuditLog(module = "attendance", action = "create")
    @RequiresPermission("hr:attendance:create")
    public Result<String> create(@Valid @RequestBody AttendanceRequest request) {
        return Result.success(String.valueOf(attendanceService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "attendance", action = "update")
    @RequiresPermission("hr:attendance:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody AttendanceRequest request) {
        attendanceService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "attendance", action = "delete")
    @RequiresPermission("hr:attendance:delete")
    public Result<Void> delete(@PathVariable Long id) {
        attendanceService.delete(id);
        return Result.success();
    }
}
