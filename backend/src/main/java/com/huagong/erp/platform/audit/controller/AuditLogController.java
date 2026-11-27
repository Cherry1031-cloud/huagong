package com.huagong.erp.platform.audit.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.dto.AuditLogQuery;
import com.huagong.erp.platform.audit.dto.LoginLogQuery;
import com.huagong.erp.platform.audit.entity.SysAuditLog;
import com.huagong.erp.platform.audit.service.AuditLogService;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.log.entity.SysLoginLog;
import com.huagong.erp.platform.tenant.service.TenantAccess;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping("/audit-logs")
    @RequiresPermission("system:audit:query")
    public Result<PageResult<SysAuditLog>> auditLogs(@Valid AuditLogQuery query) {
        TenantAccess.requirePlatform();
        return Result.success(auditLogService.page(query));
    }

    @GetMapping("/login-logs")
    @RequiresPermission("system:login-log:query")
    public Result<PageResult<SysLoginLog>> loginLogs(@Valid LoginLogQuery query) {
        TenantAccess.requirePlatform();
        return Result.success(auditLogService.pageLoginLogs(query));
    }
}
