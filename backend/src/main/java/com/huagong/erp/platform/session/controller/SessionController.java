package com.huagong.erp.platform.session.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.session.dto.SessionView;
import com.huagong.erp.platform.session.service.SessionRegistryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system/sessions")
@RequiredArgsConstructor
public class SessionController {

    private final SessionRegistryService sessionService;

    @GetMapping
    @RequiresPermission("system:session:query")
    public Result<PageResult<SessionView>> page(@RequestParam(required = false) Long tenantId,
                                                @RequestParam(defaultValue = "1") long current,
                                                @RequestParam(defaultValue = "20") long size) {
        boolean superUser = isSuper();
        return Result.success(sessionService.page(tenantId, current, size, superUser));
    }

    @PostMapping("/{sessionId}/kick")
    @AuditLog(module = "system_session", action = "kick")
    @RequiresPermission("system:session:kick")
    public Result<Boolean> kick(@PathVariable String sessionId,
                                @RequestParam(required = false) Long tenantId,
                                @RequestParam(required = false) String reason) {
        return Result.success(sessionService.kick(sessionId, tenantId, isSuper()));
    }

    @PostMapping("/kick-user")
    @AuditLog(module = "system_session", action = "kick-user")
    @RequiresPermission("system:session:kick")
    public Result<Integer> kickUser(@RequestParam Long userId,
                                    @RequestParam(required = false) Long tenantId,
                                    @RequestParam(required = false) String reason) {
        return Result.success(sessionService.kickUser(userId, tenantId, isSuper()));
    }

    private boolean isSuper() {
        return CurrentUser.require().roles() != null && CurrentUser.require().roles().contains("R_SUPER");
    }
}
