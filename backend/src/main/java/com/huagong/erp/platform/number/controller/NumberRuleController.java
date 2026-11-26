package com.huagong.erp.platform.number.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.number.dto.NumberRuleRequest;
import com.huagong.erp.platform.number.entity.SysNumberRule;
import com.huagong.erp.platform.number.service.NumberRuleService;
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
@RequestMapping("/api/v1/system/number-rules")
@RequiredArgsConstructor
public class NumberRuleController {

    private final NumberRuleService numberRuleService;

    @GetMapping
    @RequiresPermission("system:number-rule:query")
    public Result<List<SysNumberRule>> list() {
        return Result.success(numberRuleService.list());
    }

    @PostMapping
    @RequiresPermission("system:number-rule:create")
    public Result<String> create(@Valid @RequestBody NumberRuleRequest request) {
        return Result.success(String.valueOf(numberRuleService.create(request)));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:number-rule:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody NumberRuleRequest request) {
        numberRuleService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:number-rule:delete")
    public Result<Void> delete(@PathVariable Long id) {
        numberRuleService.delete(id);
        return Result.success();
    }

    @GetMapping("/{code}/preview")
    @RequiresPermission("system:number-rule:query")
    public Result<String> preview(@PathVariable String code) {
        return Result.success(numberRuleService.preview(code));
    }
}
