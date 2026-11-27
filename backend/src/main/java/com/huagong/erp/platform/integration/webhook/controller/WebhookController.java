package com.huagong.erp.platform.integration.webhook.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.integration.webhook.dto.WebhookQuery;
import com.huagong.erp.platform.integration.webhook.dto.WebhookRequest;
import com.huagong.erp.platform.integration.webhook.dto.WebhookView;
import com.huagong.erp.platform.integration.webhook.service.WebhookService;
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
@RequestMapping("/api/v1/system/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;

    @GetMapping
    @RequiresPermission("system:webhook:query")
    public Result<PageResult<WebhookView>> page(@Valid WebhookQuery query) {
        return Result.success(webhookService.page(query));
    }

    @PostMapping
    @AuditLog(module = "webhook", action = "create")
    @RequiresPermission("system:webhook:create")
    public Result<String> create(@Valid @RequestBody WebhookRequest request) {
        return Result.success(String.valueOf(webhookService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "webhook", action = "update")
    @RequiresPermission("system:webhook:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody WebhookRequest request) {
        webhookService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "webhook", action = "delete")
    @RequiresPermission("system:webhook:delete")
    public Result<Void> delete(@PathVariable Long id) {
        webhookService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/test")
    @AuditLog(module = "webhook", action = "test")
    @RequiresPermission("system:webhook:test")
    public Result<Void> test(@PathVariable Long id) {
        webhookService.test(id);
        return Result.success();
    }
}
