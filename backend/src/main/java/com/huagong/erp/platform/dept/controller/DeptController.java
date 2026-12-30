package com.huagong.erp.platform.dept.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.dept.dto.DeptNode;
import com.huagong.erp.platform.dept.dto.DeptRequest;
import com.huagong.erp.platform.dept.service.DeptService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/system/depts")
@RequiredArgsConstructor
public class DeptController {

    private final DeptService deptService;

    @GetMapping("/tree")
    @RequiresPermission("system:dept:query")
    public Result<List<DeptNode>> tree() {
        return Result.success(deptService.tree());
    }

    /** Department dropdown options; requires login only, not dept admin permission. */
    @GetMapping("/options")
    public Result<List<DeptNode>> options() {
        return Result.success(deptService.tree());
    }

    @PostMapping
    @AuditLog(module = "dept", action = "create")
    @RequiresPermission("system:dept:create")
    public Result<String> create(@Valid @RequestBody DeptRequest request) {
        return Result.success(String.valueOf(deptService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "dept", action = "update")
    @RequiresPermission("system:dept:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody DeptRequest request) {
        deptService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "dept", action = "delete")
    @RequiresPermission("system:dept:delete")
    public Result<Void> delete(@PathVariable Long id) {
        deptService.delete(id);
        return Result.success();
    }
}
