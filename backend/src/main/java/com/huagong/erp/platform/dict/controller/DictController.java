package com.huagong.erp.platform.dict.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.dict.dto.DictItemRequest;
import com.huagong.erp.platform.dict.dto.DictTypeQuery;
import com.huagong.erp.platform.dict.dto.DictTypeRequest;
import com.huagong.erp.platform.dict.entity.SysDictItem;
import com.huagong.erp.platform.dict.entity.SysDictType;
import com.huagong.erp.platform.dict.service.DictService;
import com.huagong.erp.platform.tenant.service.TenantAccess;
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
@RequestMapping("/api/v1/system")
@RequiredArgsConstructor
public class DictController {

    private final DictService dictService;

    @GetMapping("/dict-types")
    @RequiresPermission("system:dict:query")
    public Result<PageResult<SysDictType>> pageTypes(@Valid DictTypeQuery query) {
        TenantAccess.requirePlatform();
        return Result.success(dictService.pageTypes(query));
    }

    @GetMapping("/dict-types/all")
    @RequiresPermission("system:dict:query")
    public Result<List<SysDictType>> allTypes() {
        TenantAccess.requirePlatform();
        return Result.success(dictService.allTypes());
    }

    @PostMapping("/dict-types")
    @RequiresPermission("system:dict:create")
    public Result<String> createType(@Valid @RequestBody DictTypeRequest request) {
        TenantAccess.requirePlatform();
        return Result.success(String.valueOf(dictService.createType(request)));
    }

    @PutMapping("/dict-types/{id}")
    @RequiresPermission("system:dict:update")
    public Result<Void> updateType(@PathVariable Long id, @Valid @RequestBody DictTypeRequest request) {
        TenantAccess.requirePlatform();
        dictService.updateType(id, request);
        return Result.success();
    }

    @DeleteMapping("/dict-types/{id}")
    @RequiresPermission("system:dict:delete")
    public Result<Void> deleteType(@PathVariable Long id) {
        TenantAccess.requirePlatform();
        dictService.deleteType(id);
        return Result.success();
    }

    @GetMapping("/dict-items")
    @RequiresPermission("system:dict:query")
    public Result<List<SysDictItem>> items(@RequestParam String type) {
        TenantAccess.requirePlatform();
        return Result.success(dictService.items(type, false));
    }

    @PostMapping("/dict-items")
    @RequiresPermission("system:dict:create")
    public Result<String> createItem(@Valid @RequestBody DictItemRequest request) {
        TenantAccess.requirePlatform();
        return Result.success(String.valueOf(dictService.createItem(request)));
    }

    @PutMapping("/dict-items/{id}")
    @RequiresPermission("system:dict:update")
    public Result<Void> updateItem(@PathVariable Long id, @Valid @RequestBody DictItemRequest request) {
        TenantAccess.requirePlatform();
        dictService.updateItem(id, request);
        return Result.success();
    }

    @DeleteMapping("/dict-items/{id}")
    @RequiresPermission("system:dict:delete")
    public Result<Void> deleteItem(@PathVariable Long id) {
        TenantAccess.requirePlatform();
        dictService.deleteItem(id);
        return Result.success();
    }

    /**
     * Enabled items for dropdowns. Any authenticated user can read dictionaries.
     */
    @GetMapping("/dicts/{type}")
    public Result<List<SysDictItem>> enabledItems(@PathVariable String type) {
        return Result.success(dictService.enabledItems(type));
    }
}
