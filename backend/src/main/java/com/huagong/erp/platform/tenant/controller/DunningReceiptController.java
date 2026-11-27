package com.huagong.erp.platform.tenant.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.tenant.dto.DunningReceiptRequest;
import com.huagong.erp.platform.tenant.service.DunningReceiptService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/billing/dunning")
@RequiredArgsConstructor
public class DunningReceiptController {

    private final DunningReceiptService receiptService;

    @PostMapping("/receipt")
    public Result<Void> receipt(
            @Valid @RequestBody DunningReceiptRequest request,
            @RequestHeader(value = "X-Dunning-Signature", required = false) String signature) {
        receiptService.receive(request, signature);
        return Result.success();
    }
}
