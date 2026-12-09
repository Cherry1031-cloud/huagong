package com.huagong.erp.platform.inventory.serial.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.serial.service.SerialNumberService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/trace")
public class SerialTraceController {

    private final SerialNumberService service;

    public SerialTraceController(SerialNumberService service) {
        this.service = service;
    }

    @GetMapping("/serial")
    @RequiresPermission("inv:batch:query")
    public Result<SerialNumberService.SerialTrace> trace(
            @RequestParam String serialNo,
            @RequestParam(required = false) Long productId) {
        return Result.success(service.trace(serialNo, productId));
    }
}
