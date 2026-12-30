package com.huagong.erp.platform.hr.employee.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.hr.employee.dto.ChangeRequest;
import com.huagong.erp.platform.hr.employee.dto.ChangeView;
import com.huagong.erp.platform.hr.employee.dto.ContractRequest;
import com.huagong.erp.platform.hr.employee.dto.ContractView;
import com.huagong.erp.platform.hr.employee.dto.EmployeeQuery;
import com.huagong.erp.platform.hr.employee.dto.EmployeeOverviewView;
import com.huagong.erp.platform.hr.employee.dto.EmployeeRequest;
import com.huagong.erp.platform.hr.employee.dto.EmployeeView;
import com.huagong.erp.platform.hr.employee.dto.OnboardRequest;
import com.huagong.erp.platform.hr.employee.dto.RegularizeRequest;
import com.huagong.erp.platform.hr.employee.service.EmployeeOverviewService;
import com.huagong.erp.platform.hr.employee.service.EmployeeService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/hr/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;
    private final EmployeeOverviewService overviewService;

    @GetMapping
    @RequiresPermission("hr:employee:query")
    public Result<PageResult<EmployeeView>> page(@Valid EmployeeQuery query) {
        return Result.success(employeeService.page(query));
    }

    /** Minimal dropdown options; requires login only, not HR management permission. */
    @GetMapping("/options")
    public Result<List<com.huagong.erp.platform.hr.employee.dto.EmployeeOption>> options() {
        return Result.success(employeeService.options());
    }

    @PostMapping("/{id}/onboard")
    @AuditLog(module = "employee", action = "onboard")
    @RequiresPermission("hr:employee:update")
    public Result<Void> onboard(@PathVariable Long id, @Valid @RequestBody OnboardRequest request) {
        employeeService.onboard(id, request);
        return Result.success();
    }

    @PostMapping("/{id}/regularize")
    @AuditLog(module = "employee", action = "regularize")
    @RequiresPermission("hr:employee:update")
    public Result<Void> regularize(@PathVariable Long id, @Valid @RequestBody RegularizeRequest request) {
        employeeService.regularize(id, request);
        return Result.success();
    }

    @GetMapping("/{id}")
    @RequiresPermission("hr:employee:query")
    public Result<EmployeeView> view(@PathVariable Long id) {
        return Result.success(employeeService.view(id));
    }

    @PostMapping
    @AuditLog(module = "employee", action = "create")
    @RequiresPermission("hr:employee:create")
    public Result<String> create(@Valid @RequestBody EmployeeRequest request) {
        return Result.success(String.valueOf(employeeService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "employee", action = "update")
    @RequiresPermission("hr:employee:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody EmployeeRequest request) {
        employeeService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "employee", action = "delete")
    @RequiresPermission("hr:employee:delete")
    public Result<Void> delete(@PathVariable Long id) {
        employeeService.delete(id);
        return Result.success();
    }

    @GetMapping("/{id}/overview")
    @RequiresPermission("hr:employee:query")
    public Result<EmployeeOverviewView> overview(@PathVariable Long id) {
        return Result.success(overviewService.overview(id));
    }

    @GetMapping("/{id}/contracts")
    @RequiresPermission("hr:employee:query")
    public Result<List<ContractView>> contracts(@PathVariable Long id) {
        return Result.success(employeeService.contracts(id));
    }

    @PostMapping("/{id}/contracts")
    @AuditLog(module = "employee", action = "contract-create")
    @RequiresPermission("hr:employee:update")
    public Result<String> createContract(@PathVariable Long id,
                                         @Valid @RequestBody ContractRequest request) {
        return Result.success(String.valueOf(employeeService.createContract(id, request)));
    }

    @PutMapping("/{id}/contracts/{contractId}")
    @AuditLog(module = "employee", action = "contract-update")
    @RequiresPermission("hr:employee:update")
    public Result<Void> updateContract(@PathVariable Long id, @PathVariable Long contractId,
                                       @Valid @RequestBody ContractRequest request) {
        employeeService.updateContract(id, contractId, request);
        return Result.success();
    }

    @GetMapping("/{id}/changes")
    @RequiresPermission("hr:employee:query")
    public Result<List<ChangeView>> changes(@PathVariable Long id) {
        return Result.success(employeeService.changes(id));
    }

    @PostMapping("/{id}/changes")
    @AuditLog(module = "employee", action = "change-create")
    @RequiresPermission("hr:employee:update")
    public Result<String> createChange(@PathVariable Long id,
                                       @Valid @RequestBody ChangeRequest request) {
        return Result.success(String.valueOf(employeeService.createChange(id, request)));
    }
}
