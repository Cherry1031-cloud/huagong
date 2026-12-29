package com.huagong.erp.platform.report.service;

import com.huagong.erp.common.excel.ExcelExportUtil;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.auth.security.PermissionChecker;
import com.huagong.erp.platform.report.dto.ReportDtos;
import com.huagong.erp.platform.report.handler.ReportHandler;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ReportService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final Map<String, ReportHandler> handlers;

    public ReportService(JdbcTemplate jdbc, ObjectMapper objectMapper,
                         List<ReportHandler> handlers) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.handlers = handlers.stream()
                .collect(Collectors.toMap(ReportHandler::key, Function.identity()));
    }

    public List<ReportDtos.CatalogGroup> catalog() {
        List<ReportDtos.DefinitionView> definitions = definitions();
        Map<String, List<ReportDtos.DefinitionView>> byCategory = new LinkedHashMap<>();
        for (ReportDtos.DefinitionView definition : definitions) {
            byCategory.computeIfAbsent(definition.category(), key -> new ArrayList<>())
                    .add(definition);
        }
        return byCategory.entrySet().stream()
                .map(entry -> new ReportDtos.CatalogGroup(entry.getKey(), entry.getValue()))
                .toList();
    }

    public List<ReportDtos.DefinitionView> definitions() {
        return jdbc.query("""
                SELECT * FROM sys_report_definition
                WHERE tenant_id = ? AND status = 1 AND deleted_at IS NULL
                ORDER BY category, sort, id
                """, (rs, rowNum) -> new DefinitionRow(rs.getString("permission"), new ReportDtos.DefinitionView(
                rs.getString("code"), rs.getString("name"), rs.getString("category"),
                rs.getString("description"), parameters(rs.getString("param_schema")))),
                tenantId()).stream()
                .filter(row -> canAccessPermission(row.permission()))
                .map(DefinitionRow::view)
                .toList();
    }

    public ReportDtos.ReportResult query(String code, ReportDtos.QueryRequest request) {
        Definition definition = definition(code);
        Map<String, String> params = request.params() == null ? Map.of() : request.params();
        validate(definition.parameters(), params);
        int page = request.page() == null ? 1 : Math.max(request.page(), 1);
        int size = request.size() == null ? 20 : Math.min(Math.max(request.size(), 1), 200);
        ReportHandler handler = handler(definition.handlerKey());
        ReportHandler.ReportData data = handler.query(params, page, size);
        return new ReportDtos.ReportResult(handler.columns(), data.rows(), data.total(),
                page, size);
    }

    public ReportDtos.AggregateResult aggregate(String code, ReportDtos.AggregateRequest request) {
        Definition definition = definition(code);
        Map<String, String> params = request.params() == null ? Map.of() : request.params();
        validate(definition.parameters(), params);
        ReportHandler handler = handler(definition.handlerKey());
        if (request.dimension() == null || request.metric() == null) {
            throw BizException.badRequest("聚合维度和指标不能为空");
        }
        return handler.aggregate(params, request.dimension(), request.metric());
    }

    public void export(String code, Map<String, String> params,
                       HttpServletResponse response) throws IOException {
        Definition definition = definition(code);
        Map<String, String> values = params == null ? Map.of() : params;
        validate(definition.parameters(), values);
        ReportHandler handler = handler(definition.handlerKey());
        ReportHandler.ReportData data = handler.query(values, 1, 10000);
        List<String> headers = handler.columns().stream()
                .map(ReportDtos.ReportColumn::label).toList();
        ExcelExportUtil.write(response, definition.name() + ".xlsx", headers, data.rows());
    }

    private Definition definition(String code) {
        List<Definition> rows = jdbc.query("""
                SELECT * FROM sys_report_definition
                WHERE tenant_id = ? AND code = ? AND status = 1 AND deleted_at IS NULL
                """, (rs, rowNum) -> new Definition(rs.getString("name"),
                rs.getString("handler_key"), parameters(rs.getString("param_schema")),
                rs.getString("permission")),
                tenantId(), code);
        if (rows.isEmpty()) {
            throw BizException.notFound("报表不存在或已停用");
        }
        Definition def = rows.get(0);
        if (!canAccessPermission(def.permission())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看该业务报表");
        }
        return def;
    }

    private boolean canAccessPermission(String permission) {
        return permission == null || permission.isBlank() || PermissionChecker.has(permission);
    }

    private record DefinitionRow(String permission, ReportDtos.DefinitionView view) {
    }

    private ReportHandler handler(String key) {
        ReportHandler handler = handlers.get(key);
        if (handler == null) {
            throw BizException.badRequest("报表处理器未注册：" + key);
        }
        return handler;
    }

    private void validate(List<ReportDtos.ParameterView> parameters,
                          Map<String, String> params) {
        Map<String, ReportDtos.ParameterView> byKey = parameters.stream()
                .collect(Collectors.toMap(ReportDtos.ParameterView::key, Function.identity()));
        for (String key : params.keySet()) {
            if (!byKey.containsKey(key)) {
                throw BizException.badRequest("不支持的报表参数：" + key);
            }
        }
        for (ReportDtos.ParameterView parameter : parameters) {
            String value = params.get(parameter.key());
            if (parameter.required() && (value == null || value.isBlank())) {
                throw BizException.badRequest("报表参数必填：" + parameter.label());
            }
            if (value == null || value.isBlank()) {
                continue;
            }
            if ("DATE".equalsIgnoreCase(parameter.type())) {
                try {
                    LocalDate.parse(value.trim());
                } catch (RuntimeException ex) {
                    throw BizException.badRequest("报表参数日期格式不正确：" + parameter.label());
                }
            } else if ("NUMBER".equalsIgnoreCase(parameter.type())) {
                try {
                    new BigDecimal(value.trim());
                } catch (RuntimeException ex) {
                    throw BizException.badRequest("报表参数必须是数字：" + parameter.label());
                }
            }
        }
    }

    private List<ReportDtos.ParameterView> parameters(String schema) {
        if (schema == null || schema.isBlank()) {
            return List.of();
        }
        try {
            JsonNode node = objectMapper.readTree(schema);
            List<ReportDtos.ParameterView> result = new ArrayList<>();
            node.forEach(item -> result.add(new ReportDtos.ParameterView(
                    item.path("key").asText(), item.path("label").asText(),
                    item.path("type").asText("STRING"),
                    item.path("required").asBoolean(false))));
            return result;
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private long tenantId() {
        return com.huagong.erp.common.tenant.TenantContext.getOrDefault();
    }

    private record Definition(String name, String handlerKey,
                              List<ReportDtos.ParameterView> parameters,
                              String permission) {
    }
}
