package com.huagong.erp.platform.designer.printtemplate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public final class PrintTemplateDtos {

    private PrintTemplateDtos() {
    }

    public record TemplateRequest(
            @NotBlank @Size(max = 50) String bizType,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String name,
            @NotBlank String content,
            Integer status
    ) {
    }

    public record TemplateView(
            String id, String bizType, String code, String name, String content,
            int status, String createdAt, String updatedAt
    ) {
    }

    public record RenderRequest(@NotNull Map<String, String> data) {
    }

    public record RenderResult(String html, List<String> missing) {
    }

    public record BatchPdfRequest(
            @NotNull Long templateId,
            @NotNull @Size(min = 1, max = 200) List<Map<String, String>> records,
            @Size(max = 100) String watermark,
            @Size(max = 100) String filenamePrefix
    ) {
    }
}
