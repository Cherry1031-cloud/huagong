package com.huagong.erp.platform.performance.payroll.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.payroll.dto.GenerateRequest;
import com.huagong.erp.platform.performance.payroll.dto.PayrollQuery;
import com.huagong.erp.platform.performance.payroll.dto.PayrollUpdateRequest;
import com.huagong.erp.platform.performance.payroll.dto.PayrollView;
import com.huagong.erp.platform.performance.payroll.service.PayrollService;
import com.huagong.erp.platform.export.service.ExportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/performance/payrolls")
@RequiredArgsConstructor
public class PayrollController {

    private final PayrollService payrollService;
    private final ExportService exportService;

    @GetMapping
    @RequiresPermission("hr:payroll:query")
    public Result<PageResult<PayrollView>> page(@Valid PayrollQuery query) {
        return Result.success(payrollService.page(query));
    }

    @GetMapping("/my")
    public Result<PageResult<PayrollView>> myPayrolls(
            @Valid PageParam query, @AuthenticationPrincipal LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return Result.success(payrollService.myPage(user.id(), query));
    }

    @GetMapping("/export")
    @RequiresPermission("hr:payroll:query")
    public void export(@Valid PayrollQuery query, HttpServletResponse response) throws IOException {
        exportService.exportPayrolls(query, response);
    }

    @GetMapping("/{id}")
    @RequiresPermission("hr:payroll:query")
    public Result<PayrollView> get(@PathVariable Long id) {
        return Result.success(payrollService.get(id));
    }

    @PostMapping("/generate")
    @AuditLog(module = "payroll", action = "generate")
    @RequiresPermission("hr:payroll:generate")
    public Result<Integer> generate(@Valid @RequestBody GenerateRequest request) {
        return Result.success(payrollService.generate(request.period()));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "payroll", action = "update")
    @RequiresPermission("hr:payroll:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody PayrollUpdateRequest request) {
        payrollService.update(id, request);
        return Result.success();
    }

    @PostMapping("/{id}/pay")
    @AuditLog(module = "payroll", action = "pay")
    @RequiresPermission("hr:payroll:pay")
    public Result<Void> pay(@PathVariable Long id) {
        payrollService.pay(id);
        return Result.success();
    }
}
