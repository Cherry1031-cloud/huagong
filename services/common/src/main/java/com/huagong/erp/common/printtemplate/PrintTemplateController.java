package com.huagong.erp.common.printtemplate;

import com.huagong.erp.common.api.ApiResult;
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

/**
 * Generic per-service print template endpoints, e.g.
 * /api/v1/crm/print-templates.
 */
@RestController
@RequestMapping("/api/v1/${service.tenant.service-name}/print-templates")
public class PrintTemplateController {

    private final PrintTemplateService service;

    public PrintTemplateController(PrintTemplateService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<List<PrintTemplateDtos.TemplateView>> templates(
            @RequestParam(required = false) String bizType) {
        return ApiResult.success(service.templates(bizType));
    }

    @GetMapping("/{id}")
    public ApiResult<PrintTemplateDtos.TemplateView> template(@PathVariable long id) {
        return ApiResult.success(service.template(id));
    }

    @PostMapping
    public ApiResult<String> createTemplate(
            @Valid @RequestBody PrintTemplateDtos.TemplateRequest request) {
        return ApiResult.success(String.valueOf(service.createTemplate(request)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> updateTemplate(
            @PathVariable long id,
            @Valid @RequestBody PrintTemplateDtos.TemplateRequest request) {
        service.updateTemplate(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> disableTemplate(@PathVariable long id) {
        service.disableTemplate(id);
        return ApiResult.success();
    }

    @PostMapping("/{id}/render")
    public ApiResult<PrintTemplateDtos.RenderResult> render(
            @PathVariable long id,
            @Valid @RequestBody PrintTemplateDtos.RenderRequest request) {
        return ApiResult.success(service.render(id, request.data()));
    }
}
