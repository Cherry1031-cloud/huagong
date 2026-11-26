package com.huagong.erp.platform.sales.price.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.sales.price.dto.PriceMatchView;
import com.huagong.erp.platform.sales.price.dto.PricePolicyQuery;
import com.huagong.erp.platform.sales.price.dto.PricePolicyRequest;
import com.huagong.erp.platform.sales.price.dto.PricePolicyView;
import com.huagong.erp.platform.sales.price.service.PricePolicyService;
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

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/sales/price-policies")
@RequiredArgsConstructor
public class PricePolicyController {

    private final PricePolicyService pricePolicyService;

    @GetMapping
    @RequiresPermission("sal:price:query")
    public Result<PageResult<PricePolicyView>> page(@Valid PricePolicyQuery query) {
        return Result.success(pricePolicyService.page(query));
    }

    @GetMapping("/match")
    @RequiresPermission("sal:price:query")
    public Result<PriceMatchView> match(@RequestParam(required = false) Long customerId,
                                        @RequestParam Long productId,
                                        @RequestParam(required = false) BigDecimal quantity) {
        return Result.success(pricePolicyService.match(customerId, productId, quantity));
    }

    @PostMapping
    @AuditLog(module = "price_policy", action = "create")
    @RequiresPermission("sal:price:create")
    public Result<String> create(@Valid @RequestBody PricePolicyRequest request) {
        return Result.success(String.valueOf(pricePolicyService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "price_policy", action = "update")
    @RequiresPermission("sal:price:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody PricePolicyRequest request) {
        pricePolicyService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "price_policy", action = "delete")
    @RequiresPermission("sal:price:delete")
    public Result<Void> delete(@PathVariable Long id) {
        pricePolicyService.delete(id);
        return Result.success();
    }
}
