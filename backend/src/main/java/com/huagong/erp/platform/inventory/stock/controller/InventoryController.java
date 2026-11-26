package com.huagong.erp.platform.inventory.stock.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.stock.dto.InventoryQuery;
import com.huagong.erp.platform.inventory.stock.dto.InventorySummary;
import com.huagong.erp.platform.inventory.stock.dto.InventoryTransactionView;
import com.huagong.erp.platform.inventory.stock.dto.InventoryView;
import com.huagong.erp.platform.inventory.stock.service.InventoryService;
import com.huagong.erp.platform.export.service.ExportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;
    private final ExportService exportService;

    @GetMapping("/stocks")
    @RequiresPermission("inv:stock:query")
    public Result<PageResult<InventoryView>> stocks(@Valid InventoryQuery query) {
        return Result.success(inventoryService.page(query));
    }

    @GetMapping("/stocks/export")
    @RequiresPermission("inv:stock:query")
    public void export(@Valid InventoryQuery query, HttpServletResponse response) throws IOException {
        exportService.exportInventory(query, response);
    }

    @GetMapping("/stocks/summary")
    @RequiresPermission("inv:stock:query")
    public Result<InventorySummary> summary(@Valid InventoryQuery query) {
        return Result.success(inventoryService.summary(query));
    }

    @GetMapping("/transactions")
    @RequiresPermission("inv:stock:query")
    public Result<PageResult<InventoryTransactionView>> transactions(@Valid InventoryQuery query) {
        return Result.success(inventoryService.transactions(query));
    }
}
