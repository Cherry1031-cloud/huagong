package com.huagong.erp.platform.tenant.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.tenant.dto.TenantBrandingView;
import com.huagong.erp.platform.tenant.service.TenantBrandingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/tenant")
@RequiredArgsConstructor
public class PublicTenantController {

    private final TenantBrandingService brandingService;

    @GetMapping("/branding")
    public Result<TenantBrandingView> branding(
            @RequestParam(value = "tenantCode", required = false) String tenantCode,
            @RequestHeader(value = "X-Forwarded-Host", required = false) String forwardedHost,
            @RequestHeader(value = HttpHeaders.HOST, required = false) String host) {
        return Result.success(brandingService.resolve(tenantCode, forwardedHost, host));
    }

    /**
     * Public login helper: lets mobile/web clients discover which active enterprise(s) a username
     * belongs to so users only type username + password instead of memorizing a tenant code.
     */
    @GetMapping("/lookup")
    public Result<java.util.List<com.huagong.erp.platform.tenant.dto.TenantLookupView>> lookup(
            @RequestParam("username") String username) {
        return Result.success(brandingService.lookupByUsername(username));
    }
}
