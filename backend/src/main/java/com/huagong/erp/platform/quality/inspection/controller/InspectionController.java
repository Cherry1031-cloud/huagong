package com.huagong.erp.platform.quality.inspection.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.quality.inspection.dto.InspectionQuery;
import com.huagong.erp.platform.quality.inspection.dto.InspectionRequest;
import com.huagong.erp.platform.quality.inspection.dto.InspectionView;
import com.huagong.erp.platform.quality.inspection.service.InspectionService;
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
@RequestMapping("/api/v1/quality/inspections")
@RequiredArgsConstructor
public class InspectionController {

    private final InspectionService service;

    @GetMapping
    @RequiresPermission("qua:inspection:query")
    public Result<PageResult<InspectionView>> page(@Valid InspectionQuery query) {
        return Result.success(service.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("qua:inspection:query")
    public Result<InspectionView> view(@PathVariable Long id) {
        return Result.success(service.view(id));
    }

    @PostMapping
    @AuditLog(module = "quality", action = "create")
    @RequiresPermission("qua:inspection:create")
    public Result<String> create(@Valid @RequestBody InspectionRequest request) {
        return Result.success(String.valueOf(service.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "quality", action = "update")
    @RequiresPermission("qua:inspection:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody InspectionRequest request) {
        service.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "quality", action = "delete")
    @RequiresPermission("qua:inspection:delete")
    public Result<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return Result.success();
    }
}
