package com.huagong.erp.platform.designer.customfield;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/system/custom-fields")
@RequiredArgsConstructor
public class CustomFieldController {

    private final CustomFieldService service;

    /** Definitions are readable so business forms can render dynamic fields. */
    @GetMapping
    public Result<List<CustomFieldDtos.DefinitionView>> definitions(
            @RequestParam(required = false) String entityType) {
        return Result.success(service.definitions(entityType));
    }

    @PostMapping
    @AuditLog(module = "custom-field", action = "create")
    @RequiresPermission("system:custom-field:manage")
    public Result<String> create(@Valid @RequestBody CustomFieldDtos.DefinitionRequest request) {
        return Result.success(String.valueOf(service.createDefinition(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "custom-field", action = "update")
    @RequiresPermission("system:custom-field:manage")
    public Result<Void> update(@PathVariable long id,
                               @Valid @RequestBody CustomFieldDtos.DefinitionUpdateRequest request) {
        service.updateDefinition(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "custom-field", action = "delete")
    @RequiresPermission("system:custom-field:manage")
    public Result<Void> delete(@PathVariable long id) {
        service.deleteDefinition(id);
        return Result.success();
    }

    /** Any authenticated tenant user may read/write values for a record. */
    @GetMapping("/values")
    public Result<CustomFieldDtos.ValuesView> values(@RequestParam String entityType,
                                                     @RequestParam String entityId) {
        return Result.success(service.values(entityType, entityId));
    }

    @PutMapping("/values")
    public Result<Void> saveValues(@Valid @RequestBody CustomFieldDtos.ValuesRequest request) {
        service.saveValues(request);
        return Result.success();
    }
}
