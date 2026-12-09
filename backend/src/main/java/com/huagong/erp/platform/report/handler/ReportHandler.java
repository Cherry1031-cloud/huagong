package com.huagong.erp.platform.report.handler;

import com.huagong.erp.platform.report.dto.ReportDtos;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A code-registered report query. Handlers only accept whitelisted params. */
public interface ReportHandler {

    String key();

    List<ReportDtos.ReportColumn> columns();

    ReportData query(Map<String, String> params, int page, int size);

    record ReportData(List<List<Object>> rows, long total) {
    }

    /**
     * Server-side aggregation fallback: streams pages instead of truncating at
     * the browser. Handlers may override this with a single SQL GROUP BY.
     */
    default ReportDtos.AggregateResult aggregate(Map<String, String> params,
                                                 String dimension, String metric) {
        List<ReportDtos.ReportColumn> columns = columns();
        int dimensionIndex = indexOf(columns, dimension);
        int metricIndex = indexOf(columns, metric);
        if (dimensionIndex < 0 || metricIndex < 0) {
            throw new IllegalArgumentException("报表聚合字段不存在");
        }
        Map<String, BigDecimal> grouped = new LinkedHashMap<>();
        long scanned = 0;
        long sourceTotal = 0;
        int page = 1;
        int size = 1000;
        while (scanned < 200_000) {
            ReportData data = query(params, page, size);
            sourceTotal = data.total();
            if (data.rows().isEmpty()) {
                break;
            }
            for (List<Object> row : data.rows()) {
                String key = String.valueOf(row.get(dimensionIndex));
                BigDecimal value = number(row.get(metricIndex));
                grouped.merge(key, value, BigDecimal::add);
            }
            scanned += data.rows().size();
            if (scanned >= sourceTotal || data.rows().size() < size) {
                break;
            }
            page++;
        }
        List<List<Object>> rows = new ArrayList<>();
        grouped.forEach((key, value) -> {
            List<Object> row = new ArrayList<>(java.util.Collections.nCopies(columns.size(), null));
            row.set(dimensionIndex, key);
            row.set(metricIndex, value);
            rows.add(row);
        });
        return new ReportDtos.AggregateResult(columns, rows, rows.size(), sourceTotal,
                scanned, scanned < sourceTotal);
    }

    private static int indexOf(List<ReportDtos.ReportColumn> columns, String key) {
        for (int i = 0; i < columns.size(); i++) {
            if (columns.get(i).key().equals(key)) {
                return i;
            }
        }
        return -1;
    }

    private static BigDecimal number(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (RuntimeException ex) {
            return BigDecimal.ZERO;
        }
    }
}
