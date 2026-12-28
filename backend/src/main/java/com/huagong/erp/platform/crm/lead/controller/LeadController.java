package com.huagong.erp.platform.crm.lead.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowRequest;
import com.huagong.erp.platform.crm.lead.dto.LeadFollowView;
import com.huagong.erp.platform.crm.lead.dto.LeadQuery;
import com.huagong.erp.platform.crm.lead.dto.LeadRequest;
import com.huagong.erp.platform.crm.lead.dto.LeadView;
import com.huagong.erp.platform.crm.lead.service.LeadService;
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
@RequestMapping("/api/v1/crm/leads")
@RequiredArgsConstructor
public class LeadController {

    private final LeadService leadService;

    @GetMapping
    @RequiresPermission("crm:lead:query")
    public Result<PageResult<LeadView>> page(@Valid LeadQuery query) {
        return Result.success(leadService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("crm:lead:query")
    public Result<LeadView> view(@PathVariable Long id) {
        return Result.success(leadService.view(id));
    }

    @PostMapping
    @AuditLog(module = "lead", action = "create")
    @RequiresPermission("crm:lead:create")
    public Result<String> create(@Valid @RequestBody LeadRequest request) {
        return Result.success(String.valueOf(leadService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "lead", action = "update")
    @RequiresPermission("crm:lead:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody LeadRequest request) {
        leadService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "lead", action = "delete")
    @RequiresPermission("crm:lead:delete")
    public Result<Void> delete(@PathVariable Long id) {
        leadService.delete(id);
        return Result.success();
    }

    @GetMapping("/{id}/follow-ups")
    @RequiresPermission("crm:lead:query")
    public Result<List<LeadFollowView>> followUps(@PathVariable Long id) {
        return Result.success(leadService.followUps(id));
    }

    @PostMapping("/{id}/follow-ups")
    @AuditLog(module = "lead", action = "follow-up")
    @RequiresPermission("crm:lead:update")
    public Result<LeadFollowView> addFollowUp(@PathVariable Long id,
                                              @Valid @RequestBody LeadFollowRequest request) {
        return Result.success(leadService.addFollowUp(id, request));
    }

    @PostMapping("/{id}/convert")
    @AuditLog(module = "lead", action = "convert")
    @RequiresPermission("crm:lead:convert")
    public Result<String> convert(@PathVariable Long id) {
        return Result.success(String.valueOf(leadService.convert(id)));
    }
}
