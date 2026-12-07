package com.huagong.erp.platform.designer.customfield;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public final class CustomFieldDtos {

    private CustomFieldDtos() {
    }

    public record DefinitionRequest(
            @NotBlank @Size(max = 50)
            @Pattern(regexp = "[A-Za-z][A-Za-z0-9_]*",
                    message = "实体类型只能包含字母、数字和下划线")
            String entityType,
            @NotBlank @Size(max = 50)
            @Pattern(regexp = "[A-Za-z][A-Za-z0-9_]*",
                    message = "字段键只能包含字母、数字和下划线")
            String fieldKey,
            @NotBlank @Size(max = 100) String label,
            @NotBlank @Size(max = 20) String fieldType,
            List<@Size(max = 100) String> options,
            Boolean required,
            Integer sort,
            Integer status
    ) {
    }

    public record DefinitionUpdateRequest(
            @NotBlank @Size(max = 100) String label,
            List<@Size(max = 100) String> options,
            Boolean required,
            Integer sort,
            Integer status
    ) {
    }

    public record DefinitionView(
            String id, String entityType, String fieldKey, String label,
            String fieldType, List<String> options, boolean required,
            int sort, int status
    ) {
    }

    public record ValuesRequest(
            @NotBlank @Size(max = 50) String entityType,
            @NotBlank @Size(max = 64) String entityId,
            @NotNull Map<String, String> values
    ) {
    }

    public record ValuesView(
            String entityType, String entityId, Map<String, String> values
    ) {
    }
}
