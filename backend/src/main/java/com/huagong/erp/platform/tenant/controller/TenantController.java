package com.huagong.erp.platform.tenant.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.tenant.dto.DunningMessageView;
import com.huagong.erp.platform.tenant.dto.TenantAdminPasswordRequest;
import com.huagong.erp.platform.tenant.dto.TenantBillRequest;
import com.huagong.erp.platform.tenant.dto.TenantBillView;
import com.huagong.erp.platform.tenant.dto.TenantPlanView;
import com.huagong.erp.platform.tenant.dto.TenantRequest;
import com.huagong.erp.platform.tenant.dto.TenantSyncResult;
import com.huagong.erp.platform.tenant.dto.TenantView;
import com.huagong.erp.platform.tenant.service.DunningNotifier;
import com.huagong.erp.platform.tenant.service.TenantBillingService;
import com.huagong.erp.platform.tenant.service.TenantService;
import com.huagong.erp.platform.tenant.service.TenantUpgradeService;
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
@RequestMapping("/api/v1/system/tenants")
@RequiredArgsConstructor
public class TenantController {

    private final TenantService tenantService;
    private final TenantBillingService billingService;
    private final TenantUpgradeService upgradeService;
    private final DunningNotifier dunningNotifier;

    @GetMapping
    @RequiresPermission("system:tenant:query")
    public Result<PageResult<TenantView>> page(@Valid PageParam query) {
        return Result.success(tenantService.page(query));
    }

    @PostMapping
    @AuditLog(module = "tenant", action = "create")
    @RequiresPermission("system:tenant:create")
    public Result<String> create(@Valid @RequestBody TenantRequest request) {
        return Result.success(String.valueOf(tenantService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "tenant", action = "update")
    @RequiresPermission("system:tenant:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody TenantRequest request) {
        tenantService.update(id, request);
        return Result.success();
    }

    @GetMapping("/plans")
    @RequiresPermission("system:tenant:query")
    public Result<List<TenantPlanView>> plans() {
        return Result.success(billingService.plans());
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "tenant", action = "delete")
    @RequiresPermission("system:tenant:update")
    public Result<Void> delete(@PathVariable Long id) {
        tenantService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/reset-admin-password")
    @AuditLog(module = "tenant", action = "reset-admin-password")
    @RequiresPermission("system:tenant:update")
    public Result<Void> resetAdminPassword(@PathVariable Long id,
                                           @Valid @RequestBody TenantAdminPasswordRequest request) {
        tenantService.resetAdminPassword(id, request.password());
        return Result.success();
    }

    @GetMapping("/{id}/bills")
    @RequiresPermission("system:tenant:query")
    public Result<PageResult<TenantBillView>> bills(@PathVariable Long id, @Valid PageParam query) {
        return Result.success(billingService.page(id, query));
    }

    @PostMapping("/{id}/bills")
    @AuditLog(module = "tenant-bill", action = "create")
    @RequiresPermission("system:tenant:update")
    public Result<String> createBill(@PathVariable Long id, @Valid @RequestBody TenantBillRequest request) {
        return Result.success(String.valueOf(billingService.create(id, request)));
    }

    @PostMapping("/bills/{billId}/pay")
    @AuditLog(module = "tenant-bill", action = "pay")
    @RequiresPermission("system:tenant:update")
    public Result<Void> payBill(@PathVariable Long billId) {
        billingService.pay(billId);
        return Result.success();
    }

    @PostMapping("/bills/{billId}/void")
    @AuditLog(module = "tenant-bill", action = "void")
    @RequiresPermission("system:tenant:update")
    public Result<Void> voidBill(@PathVariable Long billId) {
        billingService.voidBill(billId);
        return Result.success();
    }

    @GetMapping("/{id}/dunning")
    @RequiresPermission("system:tenant:query")
    public Result<PageResult<DunningMessageView>> dunning(@PathVariable Long id,
                                                          @RequestParam(required = false) Long billId,
                                                          @Valid PageParam query) {
        return Result.success(dunningNotifier.page(id, billId, query));
    }

    @PostMapping("/dunning/{messageId}/retry")
    @AuditLog(module = "tenant-dunning", action = "retry")
    @RequiresPermission("system:tenant:update")
    public Result<Void> retryDunning(@PathVariable Long messageId) {
        dunningNotifier.retry(messageId);
        return Result.success();
    }

    @PostMapping("/{id}/sync")
    @AuditLog(module = "tenant", action = "sync")
    @RequiresPermission("system:tenant:update")
    public Result<TenantSyncResult> sync(@PathVariable Long id) {
        return Result.success(upgradeService.sync(id));
    }

    @PostMapping("/{id}/sync/full")
    @AuditLog(module = "tenant", action = "sync-full")
    @RequiresPermission("system:tenant:update")
    public Result<TenantSyncResult> syncFull(@PathVariable Long id) {
        return Result.success(upgradeService.sync(id, true));
    }

    @PostMapping("/sync")
    @AuditLog(module = "tenant", action = "sync-all")
    @RequiresPermission("system:tenant:update")
    public Result<TenantSyncResult> syncAll() {
        return Result.success(upgradeService.syncAll());
    }

    @PostMapping("/sync/full")
    @AuditLog(module = "tenant", action = "sync-all-full")
    @RequiresPermission("system:tenant:update")
    public Result<TenantSyncResult> syncAllFull() {
        return Result.success(upgradeService.syncAll(true));
    }
}
