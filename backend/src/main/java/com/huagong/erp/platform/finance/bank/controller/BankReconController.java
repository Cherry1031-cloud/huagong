package com.huagong.erp.platform.finance.bank.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.bank.dto.BankMatchCandidate;
import com.huagong.erp.platform.finance.bank.dto.BankStatementQuery;
import com.huagong.erp.platform.finance.bank.dto.BankStatementRequest;
import com.huagong.erp.platform.finance.bank.dto.BankStatementView;
import com.huagong.erp.platform.finance.bank.dto.BankSummaryView;
import com.huagong.erp.platform.finance.bank.service.BankReconService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/finance/bank-recon")
@RequiredArgsConstructor
public class BankReconController {

    private final BankReconService bankReconService;

    @GetMapping("/statements")
    @RequiresPermission("fin:recon:query")
    public Result<PageResult<BankStatementView>> page(@Valid BankStatementQuery query) {
        return Result.success(bankReconService.page(query));
    }

    @PostMapping("/statements")
    @AuditLog(module = "bank_statement", action = "create")
    @RequiresPermission("fin:recon:create")
    public Result<String> create(@Valid @RequestBody BankStatementRequest request) {
        return Result.success(String.valueOf(bankReconService.create(request)));
    }

    @PutMapping("/statements/{id}")
    @AuditLog(module = "bank_statement", action = "update")
    @RequiresPermission("fin:recon:create")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody BankStatementRequest request) {
        bankReconService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/statements/{id}")
    @AuditLog(module = "bank_statement", action = "delete")
    @RequiresPermission("fin:recon:delete")
    public Result<Void> delete(@PathVariable Long id) {
        bankReconService.delete(id);
        return Result.success();
    }

    @GetMapping("/statements/{id}/candidates")
    @RequiresPermission("fin:recon:query")
    public Result<List<BankMatchCandidate>> candidates(@PathVariable Long id) {
        return Result.success(bankReconService.candidates(id));
    }

    @PostMapping("/statements/{id}/match")
    @AuditLog(module = "bank_statement", action = "match")
    @RequiresPermission("fin:recon:match")
    public Result<Void> match(@PathVariable Long id, @RequestParam Long voucherId) {
        bankReconService.match(id, voucherId);
        return Result.success();
    }

    @PostMapping("/statements/{id}/unmatch")
    @AuditLog(module = "bank_statement", action = "unmatch")
    @RequiresPermission("fin:recon:unmatch")
    public Result<Void> unmatch(@PathVariable Long id) {
        bankReconService.unmatch(id);
        return Result.success();
    }

    @PostMapping("/auto-match")
    @AuditLog(module = "bank_statement", action = "auto-match")
    @RequiresPermission("fin:recon:match")
    public Result<Integer> autoMatch(@RequestParam Long bankAccountId) {
        return Result.success(bankReconService.autoMatch(bankAccountId));
    }

    @GetMapping("/summary")
    @RequiresPermission("fin:recon:query")
    public Result<BankSummaryView> summary(@RequestParam Long bankAccountId,
                                           @RequestParam(required = false)
                                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(bankReconService.summary(bankAccountId, to));
    }
}
