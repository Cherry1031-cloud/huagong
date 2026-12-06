package com.huagong.erp.common.customfield;

import com.huagong.erp.common.api.ApiResult;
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

import java.util.List;

/**
 * Generic per-service custom field endpoints. The path prefix follows the
 * owning service name, e.g. /api/v1/crm/custom-fields.
 */
@RestController
@RequestMapping("/api/v1/${service.tenant.service-name}/custom-fields")
public class CustomFieldController {

    private final CustomFieldService service;

    public CustomFieldController(CustomFieldService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<List<CustomFieldDtos.DefinitionView>> definitions(
            @RequestParam(required = false) String entityType) {
        return ApiResult.success(service.definitions(entityType));
    }

    @PostMapping
    public ApiResult<String> createDefinition(
            @Valid @RequestBody CustomFieldDtos.DefinitionRequest request) {
        return ApiResult.success(String.valueOf(service.createDefinition(request)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> updateDefinition(
            @PathVariable long id,
            @Valid @RequestBody CustomFieldDtos.DefinitionUpdateRequest request) {
        service.updateDefinition(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> disableDefinition(@PathVariable long id) {
        service.disableDefinition(id);
        return ApiResult.success();
    }

    @GetMapping("/values")
    public ApiResult<CustomFieldDtos.ValuesView> values(
            @RequestParam String entityType, @RequestParam String entityId) {
        return ApiResult.success(service.values(entityType, entityId));
    }

    @PutMapping("/values")
    public ApiResult<Void> saveValues(
            @Valid @RequestBody CustomFieldDtos.ValuesRequest request) {
        service.saveValues(request);
        return ApiResult.success();
    }
}
