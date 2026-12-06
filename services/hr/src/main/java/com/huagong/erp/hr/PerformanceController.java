package com.huagong.erp.hr;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/performance")
public class PerformanceController {

    private final HrService service;

    public PerformanceController(HrService service) {
        this.service = service;
    }

    @GetMapping("/salary-configs")
    public ApiResult<List<HrDtos.SalaryConfigView>> salaryConfigs() {
        return ApiResult.success(service.salaryConfigs());
    }

    @PostMapping("/salary-configs")
    public ApiResult<String> saveSalaryConfig(
            @Valid @RequestBody HrDtos.SalaryConfigRequest request) {
        return ApiResult.success(String.valueOf(service.saveSalaryConfig(request)));
    }

    @DeleteMapping("/salary-configs/{id}")
    public ApiResult<Void> deleteSalaryConfig(@PathVariable long id) {
        service.deleteSalaryConfig(id);
        return ApiResult.success();
    }

    @GetMapping("/payrolls")
    public ApiResult<PageResult<HrDtos.PayrollView>> payrolls(@Valid HrQuery query) {
        return ApiResult.success(service.payrolls(query));
    }

    @PostMapping("/payrolls/generate")
    public ApiResult<Integer> generate(@RequestParam String period) {
        return ApiResult.success(service.generatePayroll(period));
    }

    @PostMapping("/payrolls/{id}/pay")
    public ApiResult<Void> payPayroll(@PathVariable long id) {
        service.payPayroll(id);
        return ApiResult.success();
    }

    @GetMapping("/commission-rules")
    public ApiResult<List<HrDtos.CommissionRuleView>> commissionRules() {
        return ApiResult.success(service.commissionRules());
    }

    @PostMapping("/commission-rules")
    public ApiResult<String> createCommissionRule(
            @Valid @RequestBody HrDtos.CommissionRuleRequest request) {
        return ApiResult.success(String.valueOf(service.createCommissionRule(request)));
    }

    @PutMapping("/commission-rules/{id}")
    public ApiResult<Void> updateCommissionRule(
            @PathVariable long id, @Valid @RequestBody HrDtos.CommissionRuleRequest request) {
        service.updateCommissionRule(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/commission-rules/{id}")
    public ApiResult<Void> deleteCommissionRule(@PathVariable long id) {
        service.deleteCommissionRule(id);
        return ApiResult.success();
    }

    @GetMapping("/commissions")
    public ApiResult<PageResult<HrDtos.CommissionView>> commissions(@Valid HrQuery query) {
        return ApiResult.success(service.commissions(query));
    }

    @PostMapping("/commissions")
    public ApiResult<String> createCommission(
            @Valid @RequestBody HrDtos.CommissionRequest request) {
        return ApiResult.success(String.valueOf(service.createCommission(request)));
    }

    @PostMapping("/commissions/{id}/pay")
    public ApiResult<Void> payCommission(@PathVariable long id) {
        service.payCommission(id);
        return ApiResult.success();
    }
}
