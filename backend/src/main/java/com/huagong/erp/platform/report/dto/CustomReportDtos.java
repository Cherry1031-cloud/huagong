package com.huagong.erp.platform.report.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.util.List;
import java.util.Map;

public final class CustomReportDtos {

    private CustomReportDtos() {
    }

    public record SourceColumnView(String key, String label, String type,
                                   List<String> operators) {
    }

    public record JoinView(String key, String label, List<SourceColumnView> columns) {
    }

    public record SourceView(String key, String label, List<SourceColumnView> columns,
                             List<JoinView> joins) {
    }

    public record FilterPayload(String field, String operator, String value) {
    }

    public record ComputedFieldPayload(String key, String label, String expression) {
    }

    public record SaveRequest(String name, String sourceKey, String joinKey,
                              List<String> fields, List<FilterPayload> filters,
                              List<ComputedFieldPayload> computedFields,
                              Boolean shared, Integer status) {
    }

    public record DefinitionView(@JsonSerialize(using = ToStringSerializer.class) Long id,
                                 String name, String sourceKey, String sourceLabel,
                                 String joinKey, String joinLabel,
                                 List<SourceColumnView> fields, List<FilterPayload> filters,
                                 List<ComputedFieldPayload> computedFields,
                                 @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
                                 boolean shared, int status, String updatedAt) {
    }

    public record QueryRequest(Map<String, String> params, Integer page, Integer size) {
    }
}
