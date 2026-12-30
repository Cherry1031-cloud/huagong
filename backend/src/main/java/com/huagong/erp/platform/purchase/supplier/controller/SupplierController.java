package com.huagong.erp.platform.purchase.supplier.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.export.service.ExportService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.purchase.supplier.dto.SupplierQuery;
import com.huagong.erp.platform.purchase.supplier.dto.SupplierRequest;
import com.huagong.erp.platform.purchase.supplier.entity.PurSupplier;
import com.huagong.erp.platform.purchase.supplier.service.SupplierService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchase/suppliers")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService supplierService;
    private final ExportService exportService;

    @GetMapping("/export")
    @RequiresPermission("pur:supplier:query")
    public void export(@Valid SupplierQuery query, HttpServletResponse response) throws IOException {
        exportService.exportSuppliers(query, response);
    }

    @GetMapping
    @RequiresPermission("pur:supplier:query")
    public Result<PageResult<PurSupplier>> page(@Valid SupplierQuery query) {
        return Result.success(supplierService.page(query));
    }

    /** Minimal supplier dropdown options; login required only (id/code/name). */
    @GetMapping("/options")
    public Result<java.util.List<com.huagong.erp.common.api.OptionItem>> options() {
        return Result.success(supplierService.options());
    }

    @GetMapping("/{id}")
    @RequiresPermission("pur:supplier:query")
    public Result<PurSupplier> get(@PathVariable Long id) {
        return Result.success(supplierService.get(id));
    }

    @PostMapping
    @AuditLog(module = "supplier", action = "create")
    @RequiresPermission("pur:supplier:create")
    public Result<String> create(@Valid @RequestBody SupplierRequest request) {
        return Result.success(String.valueOf(supplierService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "supplier", action = "update")
    @RequiresPermission("pur:supplier:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SupplierRequest request) {
        supplierService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "supplier", action = "delete")
    @RequiresPermission("pur:supplier:delete")
    public Result<Void> delete(@PathVariable Long id) {
        supplierService.delete(id);
        return Result.success();
    }
}
