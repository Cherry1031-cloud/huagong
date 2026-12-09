package com.huagong.erp.platform.report.subscription;

import com.huagong.erp.common.api.Result;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/reports/subscriptions")
@RequiredArgsConstructor
public class ReportSubscriptionController {

    private final ReportSubscriptionService service;

    @GetMapping
    @RequiresPermission("report:query")
    public Result<List<ReportSubscriptionDtos.View>> list() {
        return Result.success(service.list());
    }

    @PostMapping
    @RequiresPermission("report:query")
    public Result<String> create(@Valid @RequestBody ReportSubscriptionDtos.Request request) {
        return Result.success(String.valueOf(service.create(request)));
    }

    @PutMapping("/{id}")
    @RequiresPermission("report:query")
    public Result<Void> update(@PathVariable Long id,
                               @Valid @RequestBody ReportSubscriptionDtos.Request request) {
        service.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("report:query")
    public Result<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/run")
    @RequiresPermission("report:query")
    public Result<Void> run(@PathVariable Long id) {
        service.runNow(id);
        return Result.success();
    }
}
