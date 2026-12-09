package com.huagong.erp.platform.report.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.report.dto.ReportDtos;
import com.huagong.erp.platform.report.service.ReportService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/catalog")
    @RequiresPermission("report:query")
    public Result<List<ReportDtos.CatalogGroup>> catalog() {
        return Result.success(service.catalog());
    }

    @PostMapping("/{code}/query")
    @RequiresPermission("report:query")
    public Result<ReportDtos.ReportResult> query(
            @PathVariable String code,
            @RequestBody @Valid ReportDtos.QueryRequest request) {
        return Result.success(service.query(code, request));
    }

    @PostMapping("/{code}/aggregate")
    @RequiresPermission("report:query")
    public Result<ReportDtos.AggregateResult> aggregate(
            @PathVariable String code,
            @RequestBody @Valid ReportDtos.AggregateRequest request) {
        return Result.success(service.aggregate(code, request));
    }

    @GetMapping("/{code}/export")
    @RequiresPermission("report:query")
    public void export(@PathVariable String code,
                       @RequestParam Map<String, String> params,
                       HttpServletResponse response) throws IOException {
        service.export(code, params, response);
    }
}
