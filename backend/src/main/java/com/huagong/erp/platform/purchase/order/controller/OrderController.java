package com.huagong.erp.platform.purchase.order.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.export.service.ExportService;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.purchase.order.dto.OrderQuery;
import com.huagong.erp.platform.purchase.order.dto.OrderRequest;
import com.huagong.erp.platform.purchase.order.dto.OrderView;
import com.huagong.erp.platform.purchase.order.dto.ReceiveRequest;
import com.huagong.erp.platform.purchase.order.service.OrderService;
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
@RequestMapping("/api/v1/purchase/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final ExportService exportService;

    @GetMapping("/export")
    @RequiresPermission("pur:order:query")
    public void export(@Valid OrderQuery query, HttpServletResponse response) throws IOException {
        exportService.exportOrders(query, response);
    }

    @GetMapping
    @RequiresPermission("pur:order:query")
    public Result<PageResult<OrderView>> page(@Valid OrderQuery query) {
        return Result.success(orderService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("pur:order:query")
    public Result<OrderView> view(@PathVariable Long id) {
        return Result.success(orderService.view(id));
    }

    @PostMapping
    @AuditLog(module = "purchase_order", action = "create")
    @RequiresPermission("pur:order:create")
    public Result<String> create(@Valid @RequestBody OrderRequest request) {
        return Result.success(String.valueOf(orderService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "purchase_order", action = "update")
    @RequiresPermission("pur:order:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody OrderRequest request) {
        orderService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "purchase_order", action = "delete")
    @RequiresPermission("pur:order:delete")
    public Result<Void> delete(@PathVariable Long id) {
        orderService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "purchase_order", action = "confirm")
    @RequiresPermission("pur:order:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        orderService.confirm(id);
        return Result.success();
    }

    @PostMapping("/{id}/receive")
    @AuditLog(module = "purchase_order", action = "receive")
    @RequiresPermission("pur:order:receive")
    public Result<String> receive(@PathVariable Long id, @Valid @RequestBody ReceiveRequest request) {
        return Result.success(orderService.receive(id, request));
    }

    @PostMapping("/{id}/withdraw")
    @AuditLog(module = "purchase_order", action = "withdraw")
    @RequiresPermission("pur:order:confirm")
    public Result<Void> withdraw(@PathVariable Long id) {
        orderService.withdraw(id);
        return Result.success();
    }

    @PostMapping("/{id}/cancel")
    @AuditLog(module = "purchase_order", action = "cancel")
    @RequiresPermission("pur:order:cancel")
    public Result<Void> cancel(@PathVariable Long id) {
        orderService.cancel(id);
        return Result.success();
    }
}
