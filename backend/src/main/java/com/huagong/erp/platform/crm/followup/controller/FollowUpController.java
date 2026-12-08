package com.huagong.erp.platform.crm.followup.controller;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.crm.followup.dto.FollowUpRequest;
import com.huagong.erp.platform.crm.followup.dto.FollowUpView;
import com.huagong.erp.platform.crm.followup.dto.WorkLogExportRow;
import com.huagong.erp.platform.crm.followup.dto.WorkLogQuery;
import com.huagong.erp.platform.crm.followup.dto.WorkLogReport;
import com.huagong.erp.platform.crm.followup.service.FollowUpService;
import jakarta.servlet.http.HttpServletResponse;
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

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/crm")
@RequiredArgsConstructor
public class FollowUpController {

    private final FollowUpService followUpService;

    @GetMapping("/customers/{customerId}/follow-ups")
    @RequiresPermission("crm:followup:query")
    public Result<PageResult<FollowUpView>> pageByCustomer(@PathVariable Long customerId,
                                                           @Valid PageParam query) {
        return Result.success(followUpService.pageByCustomer(customerId, query));
    }

    @GetMapping("/follow-ups/reminders")
    @RequiresPermission("crm:followup:query")
    public Result<PageResult<FollowUpView>> reminders(@RequestParam(defaultValue = "TODAY") String scope,
                                                      @Valid PageParam query) {
        return Result.success(followUpService.reminders(scope, query));
    }

    @GetMapping("/work-logs/export")
    @RequiresPermission("crm:worklog:query")
    public void exportWorkLog(@Valid WorkLogQuery query, HttpServletResponse response)
            throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String fileName = URLEncoder.encode("工作日志.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
        EasyExcel.write(response.getOutputStream(), WorkLogExportRow.class)
                .sheet("工作日志")
                .doWrite(followUpService.workLogExport(query));
    }

    @GetMapping("/work-logs")
    @RequiresPermission("crm:worklog:query")
    public Result<WorkLogReport> workLogs(@Valid WorkLogQuery query) {
        return Result.success(followUpService.workLog(query));
    }

    @PostMapping("/follow-ups")
    @RequiresPermission("crm:followup:create")
    public Result<String> create(@Valid @RequestBody FollowUpRequest request) {
        return Result.success(String.valueOf(followUpService.create(request)));
    }

    @PutMapping("/follow-ups/{id}")
    @RequiresPermission("crm:followup:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody FollowUpRequest request) {
        followUpService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/follow-ups/{id}")
    @RequiresPermission("crm:followup:delete")
    public Result<Void> delete(@PathVariable Long id) {
        followUpService.delete(id);
        return Result.success();
    }
}
