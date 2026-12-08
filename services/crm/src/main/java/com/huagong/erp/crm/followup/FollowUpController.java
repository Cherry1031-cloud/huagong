package com.huagong.erp.crm.followup;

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

@RestController
@RequestMapping("/api/v1/crm")
public class FollowUpController {

    private final FollowUpService service;

    public FollowUpController(FollowUpService service) {
        this.service = service;
    }

    @GetMapping("/customers/{customerId}/follow-ups")
    public ApiResult<PageResult<FollowUpView>> pageByCustomer(
            @PathVariable long customerId, @Valid FollowUpQuery query) {
        return ApiResult.success(service.pageByCustomer(customerId, query));
    }

    @GetMapping("/follow-ups/reminders")
    public ApiResult<PageResult<FollowUpView>> reminders(
            @RequestParam(defaultValue = "TODAY") String scope,
            @Valid FollowUpQuery query) {
        return ApiResult.success(service.reminders(scope, query));
    }

    @GetMapping("/work-logs")
    public ApiResult<WorkLogReport> workLog(@Valid WorkLogQuery query) {
        return ApiResult.success(service.workLog(query));
    }

    @PostMapping("/follow-ups")
    public ApiResult<String> create(@Valid @RequestBody FollowUpRequest request) {
        return ApiResult.success(String.valueOf(service.create(request)));
    }

    @PutMapping("/follow-ups/{id}")
    public ApiResult<Void> update(@PathVariable long id,
                                  @Valid @RequestBody FollowUpRequest request) {
        service.update(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/follow-ups/{id}")
    public ApiResult<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ApiResult.success();
    }
}
