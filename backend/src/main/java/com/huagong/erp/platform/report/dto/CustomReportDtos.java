package com.huagong.erp.platform.report.dto;

import java.util.List;
import java.util.Map;

public final class CustomReportDtos {

    private CustomReportDtos() {
    }

    public record SourceColumnView(String key, String label, String type,
                                   List<String> operators) {
    }

    public record SourceView(String key, String label, List<SourceColumnView> columns) {
    }

    public record FilterPayload(String field, String operator, String value) {
    }

    public record SaveRequest(String name, String sourceKey, List<String> fields,
                              List<FilterPayload> filters, Boolean shared, Integer status) {
    }

    public record DefinitionView(Long id, String name, String sourceKey, String sourceLabel,
                                 List<SourceColumnView> fields, List<FilterPayload> filters,
                                 Long ownerId, boolean shared, int status, String updatedAt) {
    }

    public record QueryRequest(Map<String, String> params, Integer page, Integer size) {
    }
}
