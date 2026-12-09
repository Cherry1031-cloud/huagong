package com.huagong.erp.platform.system.frontenderror;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/system/frontend-errors")
@RequiredArgsConstructor
public class FrontendErrorController {

    private final JdbcTemplate jdbc;

    public record ReportRequest(
            @NotBlank @Size(max = 1000) String message,
            @Size(max = 20000) String stack,
            @Size(max = 500) String pageUrl,
            @Size(max = 500) String userAgent
    ) {
    }

    @PostMapping
    public Result<Void> report(@Valid @RequestBody ReportRequest request) {
        LoginUser user = CurrentUser.get();
        jdbc.update("""
                INSERT INTO sys_frontend_error
                    (id, tenant_id, user_id, username, message, stack, page_url, user_agent)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(),
                com.huagong.erp.common.tenant.TenantContext.getOrDefault(),
                user == null ? null : user.id(), user == null ? null : user.username(),
                truncate(request.message(), 1000), truncate(request.stack(), 20000),
                truncate(request.pageUrl(), 500), truncate(request.userAgent(), 500));
        return Result.success();
    }

    @GetMapping
    @RequiresPermission("system:error:query")
    public Result<List<Map<String, Object>>> list(@RequestParam(defaultValue = "50") int limit) {
        int size = Math.min(Math.max(limit, 1), 200);
        return Result.success(jdbc.queryForList("""
                SELECT id, username, message, stack, page_url, user_agent, created_at
                  FROM sys_frontend_error
                 WHERE tenant_id = ?
                 ORDER BY created_at DESC
                 LIMIT ?
                """, com.huagong.erp.common.tenant.TenantContext.getOrDefault(), size));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
