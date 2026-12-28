package com.huagong.erp.platform.sales.contract.controller;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.sales.contract.dto.ContractExportRow;
import com.huagong.erp.platform.sales.contract.dto.ContractQuery;
import com.huagong.erp.platform.sales.contract.dto.ContractRequest;
import com.huagong.erp.platform.sales.contract.dto.ContractView;
import com.huagong.erp.platform.sales.contract.service.ContractService;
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
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/sales/contracts")
@RequiredArgsConstructor
public class ContractController {

    private final ContractService contractService;

    @GetMapping
    @RequiresPermission("sal:contract:query")
    public Result<PageResult<ContractView>> page(@Valid ContractQuery query) {
        return Result.success(contractService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("sal:contract:query")
    public Result<ContractView> view(@PathVariable Long id) {
        return Result.success(contractService.view(id));
    }

    @GetMapping("/{id}/changes")
    @RequiresPermission("sal:contract:query")
    public Result<java.util.List<com.huagong.erp.platform.sales.contract.dto.ContractChangeView>> changes(
            @PathVariable Long id) {
        return Result.success(contractService.changes(id));
    }

    @GetMapping("/export")
    @RequiresPermission("sal:contract:query")
    public void export(@Valid ContractQuery query, HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String fileName = URLEncoder.encode("合同列表.xlsx", StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
        EasyExcel.write(response.getOutputStream(), ContractExportRow.class)
                .sheet("合同")
                .doWrite(contractService.exportRows(query));
    }

    @PostMapping
    @AuditLog(module = "contract", action = "create")
    @RequiresPermission("sal:contract:create")
    public Result<String> create(@Valid @RequestBody ContractRequest request) {
        return Result.success(String.valueOf(contractService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "contract", action = "update")
    @RequiresPermission("sal:contract:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ContractRequest request) {
        contractService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "contract", action = "delete")
    @RequiresPermission("sal:contract:delete")
    public Result<Void> delete(@PathVariable Long id) {
        contractService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/submit")
    @AuditLog(module = "contract", action = "submit")
    @RequiresPermission("sal:contract:status")
    public Result<Void> submit(@PathVariable Long id) {
        contractService.submit(id);
        return Result.success();
    }

    @PostMapping("/{id}/activate")
    @AuditLog(module = "contract", action = "activate")
    @RequiresPermission("sal:contract:approve")
    public Result<Void> activate(@PathVariable Long id) {
        contractService.activate(id);
        return Result.success();
    }

    @PostMapping("/{id}/complete")
    @AuditLog(module = "contract", action = "complete")
    @RequiresPermission("sal:contract:approve")
    public Result<Void> complete(@PathVariable Long id) {
        contractService.complete(id);
        return Result.success();
    }

    @PostMapping("/{id}/close")
    @AuditLog(module = "contract", action = "close")
    @RequiresPermission("sal:contract:approve")
    public Result<Void> close(@PathVariable Long id) {
        contractService.close(id);
        return Result.success();
    }

    @PostMapping("/{id}/reopen")
    @AuditLog(module = "contract", action = "reopen")
    @RequiresPermission("sal:contract:approve")
    public Result<Void> reopen(@PathVariable Long id) {
        contractService.reopen(id);
        return Result.success();
    }
}
