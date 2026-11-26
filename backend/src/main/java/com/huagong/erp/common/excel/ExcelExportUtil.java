package com.huagong.erp.common.excel;

import com.alibaba.excel.EasyExcel;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Minimal tabular Excel export helper. Headers and rows are plain values so
 * each module can export without a dedicated row class.
 */
public final class ExcelExportUtil {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private ExcelExportUtil() {
    }

    public static void write(HttpServletResponse response, String filename, List<String> headers,
                             List<List<Object>> rows) throws IOException {
        response.setContentType(XLSX);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=UTF-8''" + encoded);
        List<List<String>> head = headers.stream().map(List::of).toList();
        EasyExcel.write(response.getOutputStream()).head(head).sheet("数据").doWrite(rows);
    }
}
