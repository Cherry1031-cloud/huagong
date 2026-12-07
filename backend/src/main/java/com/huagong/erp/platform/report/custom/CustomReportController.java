package com.huagong.erp.platform.report.custom;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.report.dto.CustomReportDtos;
import com.huagong.erp.platform.report.dto.ReportDtos;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports/custom")
public class CustomReportController {

    private final CustomReportService service;

    public CustomReportController(CustomReportService service) {
        this.service = service;
    }

    @GetMapping("/sources")
    @RequiresPermission("report:query")
    public Result<List<CustomReportDtos.SourceView>> sources() {
        return Result.success(service.sources());
    }

    @GetMapping
    @RequiresPermission("report:query")
    public Result<List<CustomReportDtos.DefinitionView>> list() {
        return Result.success(service.list());
    }

    @PostMapping
    @RequiresPermission("report:design:manage")
    public Result<String> create(@RequestBody CustomReportDtos.SaveRequest request) {
        return Result.success(String.valueOf(service.create(request)));
    }

    @PutMapping("/{id}")
    @RequiresPermission("report:design:manage")
    public Result<Void> update(@PathVariable long id,
                               @RequestBody CustomReportDtos.SaveRequest request) {
        service.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("report:design:manage")
    public Result<Void> delete(@PathVariable long id) {
        service.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/query")
    @RequiresPermission("report:query")
    public Result<ReportDtos.ReportResult> query(
            @PathVariable long id,
            @RequestBody(required = false) CustomReportDtos.QueryRequest request) {
        return Result.success(service.query(id,
                request == null ? new CustomReportDtos.QueryRequest(null, 1, 20) : request));
    }

    @GetMapping("/{id}/export")
    @RequiresPermission("report:query")
    public void export(@PathVariable long id, HttpServletResponse response)
            throws IOException {
        service.export(id, response);
    }
}
