package com.huagong.erp.platform.report.dto;

import java.util.List;
import java.util.Map;

public final class ReportDtos {

    private ReportDtos() {
    }

    public record ParameterView(String key, String label, String type, boolean required) {
    }

    public record DefinitionView(String code, String name, String category,
                                 String description, List<ParameterView> parameters) {
    }

    public record CatalogGroup(String category, List<DefinitionView> reports) {
    }

    public record QueryRequest(Map<String, String> params, Integer page, Integer size) {
    }

    public record ReportColumn(String key, String label) {
    }

    public record ReportResult(List<ReportColumn> columns, List<List<Object>> rows,
                               long total, int page, int size) {
    }

    public record AggregateRequest(Map<String, String> params, String dimension, String metric) {
    }

    public record AggregateResult(List<ReportColumn> columns, List<List<Object>> rows,
                                  long groups, long sourceTotal, long scannedRows,
                                  boolean truncated) {
    }
}
