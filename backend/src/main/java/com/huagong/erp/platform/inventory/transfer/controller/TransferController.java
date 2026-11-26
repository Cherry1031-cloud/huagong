package com.huagong.erp.platform.inventory.transfer.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.export.service.ExportService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.transfer.dto.TransferQuery;
import com.huagong.erp.platform.inventory.transfer.dto.TransferRequest;
import com.huagong.erp.platform.inventory.transfer.dto.TransferView;
import com.huagong.erp.platform.inventory.transfer.service.TransferService;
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
@RequestMapping("/api/v1/inventory/transfers")
@RequiredArgsConstructor
public class TransferController {

    private final TransferService transferService;
    private final ExportService exportService;

    @GetMapping("/export")
    @RequiresPermission("inv:transfer:query")
    public void export(@Valid TransferQuery query, HttpServletResponse response) throws IOException {
        exportService.exportTransfers(query, response);
    }

    @GetMapping
    @RequiresPermission("inv:transfer:query")
    public Result<PageResult<TransferView>> page(@Valid TransferQuery query) {
        return Result.success(transferService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("inv:transfer:query")
    public Result<TransferView> view(@PathVariable Long id) {
        return Result.success(transferService.view(id));
    }

    @PostMapping
    @AuditLog(module = "transfer", action = "create")
    @RequiresPermission("inv:transfer:create")
    public Result<String> create(@Valid @RequestBody TransferRequest request) {
        return Result.success(String.valueOf(transferService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "transfer", action = "update")
    @RequiresPermission("inv:transfer:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody TransferRequest request) {
        transferService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "transfer", action = "delete")
    @RequiresPermission("inv:transfer:delete")
    public Result<Void> delete(@PathVariable Long id) {
        transferService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "transfer", action = "confirm")
    @RequiresPermission("inv:transfer:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        transferService.confirm(id);
        return Result.success();
    }
}
