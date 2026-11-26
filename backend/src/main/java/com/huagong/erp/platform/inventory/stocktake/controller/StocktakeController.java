package com.huagong.erp.platform.inventory.stocktake.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.export.service.ExportService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeQuery;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeRequest;
import com.huagong.erp.platform.inventory.stocktake.dto.StocktakeView;
import com.huagong.erp.platform.inventory.stocktake.service.StocktakeService;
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
@RequestMapping("/api/v1/inventory/stocktakes")
@RequiredArgsConstructor
public class StocktakeController {

    private final StocktakeService stocktakeService;
    private final ExportService exportService;

    @GetMapping("/export")
    @RequiresPermission("inv:stocktake:query")
    public void export(@Valid StocktakeQuery query, HttpServletResponse response) throws IOException {
        exportService.exportStocktakes(query, response);
    }

    @GetMapping
    @RequiresPermission("inv:stocktake:query")
    public Result<PageResult<StocktakeView>> page(@Valid StocktakeQuery query) {
        return Result.success(stocktakeService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("inv:stocktake:query")
    public Result<StocktakeView> view(@PathVariable Long id) {
        return Result.success(stocktakeService.view(id));
    }

    @PostMapping
    @AuditLog(module = "stocktake", action = "create")
    @RequiresPermission("inv:stocktake:create")
    public Result<String> create(@Valid @RequestBody StocktakeRequest request) {
        return Result.success(String.valueOf(stocktakeService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "stocktake", action = "update")
    @RequiresPermission("inv:stocktake:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody StocktakeRequest request) {
        stocktakeService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "stocktake", action = "delete")
    @RequiresPermission("inv:stocktake:delete")
    public Result<Void> delete(@PathVariable Long id) {
        stocktakeService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "stocktake", action = "confirm")
    @RequiresPermission("inv:stocktake:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        stocktakeService.confirm(id);
        return Result.success();
    }
}
