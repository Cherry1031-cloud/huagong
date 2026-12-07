package com.huagong.erp.platform.report.handler;

import com.huagong.erp.platform.report.dto.ReportDtos;

import java.util.List;
import java.util.Map;

/** A code-registered report query. Handlers only accept whitelisted params. */
public interface ReportHandler {

    String key();

    List<ReportDtos.ReportColumn> columns();

    ReportData query(Map<String, String> params, int page, int size);

    record ReportData(List<List<Object>> rows, long total) {
    }
}
