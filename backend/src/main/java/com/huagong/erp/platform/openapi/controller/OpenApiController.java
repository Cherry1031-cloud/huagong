package com.huagong.erp.platform.openapi.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.openapi.dto.OpenContractView;
import com.huagong.erp.platform.openapi.dto.OpenCustomerView;
import com.huagong.erp.platform.openapi.dto.OpenReceivableView;
import com.huagong.erp.platform.openapi.security.OpenApiContext;
import com.huagong.erp.platform.openapi.service.ApiKeyService;
import com.huagong.erp.platform.openapi.service.OpenApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/open/v1")
@RequiredArgsConstructor
public class OpenApiController {

    private final OpenApiService openApiService;

    @GetMapping("/customers")
    public Result<PageResult<OpenCustomerView>> customers(PageParam query) {
        OpenApiContext.requireScope(ApiKeyService.READ_CUSTOMERS);
        return Result.success(openApiService.customers(query));
    }

    @GetMapping("/contracts")
    public Result<PageResult<OpenContractView>> contracts(PageParam query) {
        OpenApiContext.requireScope(ApiKeyService.READ_CONTRACTS);
        return Result.success(openApiService.contracts(query));
    }

    @GetMapping("/receivables")
    public Result<PageResult<OpenReceivableView>> receivables(PageParam query) {
        OpenApiContext.requireScope(ApiKeyService.READ_RECEIVABLES);
        return Result.success(openApiService.receivables(query));
    }
}
