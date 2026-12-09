package com.huagong.erp.approval;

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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/approval")
public class ApprovalController {

    private final ApprovalService service;

    public ApprovalController(ApprovalService service) {
        this.service = service;
    }

    @GetMapping("/definitions")
    public ApiResult<PageResult<ApprovalDtos.DefinitionView>> definitions(
            @Valid ApprovalQuery query) {
        return ApiResult.success(service.definitions(query));
    }

    @GetMapping("/definitions/{id}")
    public ApiResult<ApprovalDtos.DefinitionView> definition(@PathVariable long id) {
        return ApiResult.success(service.definition(id));
    }

    @PostMapping("/definitions")
    public ApiResult<String> createDefinition(
            @Valid @RequestBody ApprovalDtos.DefinitionRequest request) {
        return ApiResult.success(String.valueOf(service.createDefinition(request)));
    }

    @PutMapping("/definitions/{id}")
    public ApiResult<Void> updateDefinition(
            @PathVariable long id,
            @Valid @RequestBody ApprovalDtos.DefinitionRequest request) {
        service.updateDefinition(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/definitions/{id}")
    public ApiResult<Void> deleteDefinition(@PathVariable long id) {
        service.deleteDefinition(id);
        return ApiResult.success();
    }

    @GetMapping("/instances")
    public ApiResult<PageResult<ApprovalDtos.InstanceView>> instances(
            @Valid ApprovalQuery query) {
        return ApiResult.success(service.instances(query));
    }

    @GetMapping("/instances/{id}")
    public ApiResult<ApprovalDtos.InstanceView> instance(@PathVariable long id) {
        return ApiResult.success(service.instance(id));
    }

    @PostMapping("/instances")
    public ApiResult<String> submit(
            @Valid @RequestBody ApprovalDtos.InstanceRequest request) {
        return ApiResult.success(String.valueOf(service.submit(request)));
    }

    @PostMapping("/instances/by-biz")
    public ApiResult<String> submitByBiz(
            @Valid @RequestBody ApprovalDtos.BizInstanceRequest request) {
        Long id = service.submitByBiz(request);
        return ApiResult.success(id == null ? null : String.valueOf(id));
    }

    @PostMapping("/instances/{id}/cancel")
    public ApiResult<Void> cancel(@PathVariable long id) {
        service.cancel(id);
        return ApiResult.success();
    }

    @GetMapping("/tasks")
    public ApiResult<PageResult<ApprovalDtos.TaskView>> tasks(@Valid ApprovalQuery query) {
        return ApiResult.success(service.tasks(query));
    }

    @PostMapping("/tasks/{id}/approve")
    public ApiResult<Void> approve(@PathVariable long id,
                                   @RequestBody(required = false) ApprovalDtos.ActionRequest request) {
        service.approve(id, request == null ? null : request.comment());
        return ApiResult.success();
    }

    @PostMapping("/tasks/{id}/reject")
    public ApiResult<Void> reject(@PathVariable long id,
                                  @RequestBody(required = false) ApprovalDtos.ActionRequest request) {
        service.reject(id, request == null ? null : request.comment());
        return ApiResult.success();
    }

    @PostMapping("/condition-test")
    public ApiResult<Boolean> testCondition(@RequestBody ConditionTestRequest request) {
        ApprovalConditionEvaluator.validate(request.expression());
        java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("amount", request.amount() == null
                ? "0" : request.amount().stripTrailingZeros().toPlainString());
        values.put("biztype", request.bizType());
        values.put("bizno", request.bizNo());
        if (request.payload() != null) {
            request.payload().forEach((key, value) -> {
                String field = key.toLowerCase();
                values.put(field.startsWith("payload.") ? field : "payload." + field, value);
            });
        }
        return ApiResult.success(ApprovalConditionEvaluator.evaluate(request.expression(), values));
    }

    public record ConditionTestRequest(String expression, String bizType, String bizNo,
                                       java.math.BigDecimal amount,
                                       java.util.Map<String, String> payload) {
    }
}
