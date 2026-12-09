package com.huagong.erp.platform.designer.printtemplate;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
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
import java.util.List;

@RestController
@RequestMapping("/api/v1/system/print-templates")
@RequiredArgsConstructor
public class PrintTemplateController {

    private final PrintTemplateService service;

    /** Templates are readable so business pages can choose one to print. */
    @GetMapping
    public Result<List<PrintTemplateDtos.TemplateView>> templates(
            @RequestParam(required = false) String bizType) {
        return Result.success(service.templates(bizType));
    }

    @GetMapping("/{id}")
    @RequiresPermission("system:print-template:manage")
    public Result<PrintTemplateDtos.TemplateView> template(@PathVariable long id) {
        return Result.success(service.template(id));
    }

    @PostMapping
    @AuditLog(module = "print-template", action = "create")
    @RequiresPermission("system:print-template:manage")
    public Result<String> create(@Valid @RequestBody PrintTemplateDtos.TemplateRequest request) {
        return Result.success(String.valueOf(service.createTemplate(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "print-template", action = "update")
    @RequiresPermission("system:print-template:manage")
    public Result<Void> update(@PathVariable long id,
                               @Valid @RequestBody PrintTemplateDtos.TemplateRequest request) {
        service.updateTemplate(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "print-template", action = "delete")
    @RequiresPermission("system:print-template:manage")
    public Result<Void> delete(@PathVariable long id) {
        service.deleteTemplate(id);
        return Result.success();
    }

    /** Rendering is a normal business action, not template administration. */
    @PostMapping("/{id}/render")
    public Result<PrintTemplateDtos.RenderResult> render(
            @PathVariable long id,
            @Valid @RequestBody PrintTemplateDtos.RenderRequest request) {
        return Result.success(service.render(id, request.data()));
    }

    /** Server-side PDF for archiving or clients without a print dialog. */
    @PostMapping("/{id}/pdf")
    public void pdf(@PathVariable long id,
                    @RequestParam(required = false) String watermark,
                    @Valid @RequestBody PrintTemplateDtos.RenderRequest request,
                    HttpServletResponse response) throws IOException {
        service.renderPdf(id, request.data(), watermark, response);
    }

    /** Batch PDF archive: one ZIP with one PDF per record, optional watermark. */
    @PostMapping("/pdf/batch")
    public void pdfBatch(@Valid @RequestBody PrintTemplateDtos.BatchPdfRequest request,
                         HttpServletResponse response) throws IOException {
        service.renderPdfBatch(request, response);
    }
}
