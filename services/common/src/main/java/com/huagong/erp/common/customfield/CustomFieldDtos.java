package com.huagong.erp.common.customfield;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public final class CustomFieldDtos {

    private CustomFieldDtos() {
    }

    public record DefinitionRequest(
            @NotBlank @Size(max = 50) String entityType,
            @NotBlank @Size(max = 50) String fieldKey,
            @NotBlank @Size(max = 100) String label,
            @NotBlank @Size(max = 20) String fieldType,
            List<String> options,
            Boolean required,
            Integer status
    ) {
    }

    public record DefinitionUpdateRequest(
            @NotBlank @Size(max = 100) String label,
            List<String> options,
            Boolean required,
            Integer status
    ) {
    }

    public record DefinitionView(
            String id, String entityType, String fieldKey, String label,
            String fieldType, List<String> options, boolean required, int status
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
