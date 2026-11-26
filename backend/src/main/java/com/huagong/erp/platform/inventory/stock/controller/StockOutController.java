package com.huagong.erp.platform.inventory.stock.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.export.service.ExportService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentRequest;
import com.huagong.erp.platform.inventory.stock.dto.StockDocumentView;
import com.huagong.erp.platform.inventory.stock.dto.StockQuery;
import com.huagong.erp.platform.inventory.stock.service.StockOutService;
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
@RequestMapping("/api/v1/inventory/stock-outs")
@RequiredArgsConstructor
public class StockOutController {

    private final StockOutService stockOutService;
    private final ExportService exportService;

    @GetMapping("/export")
    @RequiresPermission("inv:stockout:query")
    public void export(@Valid StockQuery query, HttpServletResponse response) throws IOException {
        exportService.exportStockOuts(query, response);
    }

    @GetMapping
    @RequiresPermission("inv:stockout:query")
    public Result<PageResult<StockDocumentView>> page(@Valid StockQuery query) {
        return Result.success(stockOutService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("inv:stockout:query")
    public Result<StockDocumentView> view(@PathVariable Long id) {
        return Result.success(stockOutService.view(id));
    }

    @PostMapping
    @AuditLog(module = "stock_out", action = "create")
    @RequiresPermission("inv:stockout:create")
    public Result<String> create(@Valid @RequestBody StockDocumentRequest request) {
        return Result.success(String.valueOf(stockOutService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "stock_out", action = "update")
    @RequiresPermission("inv:stockout:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody StockDocumentRequest request) {
        stockOutService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "stock_out", action = "delete")
    @RequiresPermission("inv:stockout:delete")
    public Result<Void> delete(@PathVariable Long id) {
        stockOutService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "stock_out", action = "confirm")
    @RequiresPermission("inv:stockout:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        stockOutService.confirm(id);
        return Result.success();
    }
}
