package com.huagong.erp.platform.inventory.stock.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.export.service.ExportService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentRequest;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentView;
import com.huagong.erp.platform.inventory.stock.dto.StockQuery;
import com.huagong.erp.platform.inventory.stock.service.StockInService;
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
@RequestMapping("/api/v1/inventory/stock-ins")
@RequiredArgsConstructor
public class StockInController {

    private final StockInService stockInService;
    private final ExportService exportService;

    @GetMapping("/export")
    @RequiresPermission("inv:stockin:query")
    public void export(@Valid StockQuery query, HttpServletResponse response) throws IOException {
        exportService.exportStockIns(query, response);
    }

    @GetMapping
    @RequiresPermission("inv:stockin:query")
    public Result<PageResult<StockDocumentView>> page(@Valid StockQuery query) {
        return Result.success(stockInService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("inv:stockin:query")
    public Result<StockDocumentView> view(@PathVariable Long id) {
        return Result.success(stockInService.view(id));
    }

    @PostMapping
    @AuditLog(module = "stock_in", action = "create")
    @RequiresPermission("inv:stockin:create")
    public Result<String> create(@Valid @RequestBody StockDocumentRequest request) {
        return Result.success(String.valueOf(stockInService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "stock_in", action = "update")
    @RequiresPermission("inv:stockin:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody StockDocumentRequest request) {
        stockInService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "stock_in", action = "delete")
    @RequiresPermission("inv:stockin:delete")
    public Result<Void> delete(@PathVariable Long id) {
        stockInService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "stock_in", action = "confirm")
    @RequiresPermission("inv:stockin:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        stockInService.confirm(id);
        return Result.success();
    }
}
