package com.huagong.erp.platform.inventory.product.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.product.dto.ProductQuery;
import com.huagong.erp.platform.inventory.product.dto.ProductRequest;
import com.huagong.erp.platform.inventory.product.entity.InvProduct;
import com.huagong.erp.platform.inventory.product.service.ProductService;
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
@RequestMapping("/api/v1/inventory/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping
    @RequiresPermission("inv:product:query")
    public Result<PageResult<InvProduct>> page(@Valid ProductQuery query) {
        return Result.success(productService.page(query));
    }

    @PostMapping
    @AuditLog(module = "product", action = "create")
    @RequiresPermission("inv:product:create")
    public Result<String> create(@Valid @RequestBody ProductRequest request) {
        return Result.success(String.valueOf(productService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "product", action = "update")
    @RequiresPermission("inv:product:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        productService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "product", action = "delete")
    @RequiresPermission("inv:product:delete")
    public Result<Void> delete(@PathVariable Long id) {
        productService.delete(id);
        return Result.success();
    }
}
