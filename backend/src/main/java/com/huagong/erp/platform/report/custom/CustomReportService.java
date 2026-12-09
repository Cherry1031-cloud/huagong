package com.huagong.erp.platform.report.custom;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.excel.ExcelExportUtil;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.report.dto.CustomReportDtos;
import com.huagong.erp.platform.report.dto.ReportDtos;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CustomReportService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final CustomReportSourceRegistry sources;

    public CustomReportService(JdbcTemplate jdbc, ObjectMapper objectMapper,
                               CustomReportSourceRegistry sources) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.sources = sources;
    }

    public List<CustomReportDtos.SourceView> sources() {
        return sources.views();
    }

    public List<CustomReportDtos.DefinitionView> list() {
        LoginUser user = CurrentUser.require();
        return jdbc.query("""
                SELECT * FROM sys_custom_report
                WHERE tenant_id = ? AND deleted_at IS NULL
                  AND (shared = 1 OR owner_id = ?)
                ORDER BY updated_at DESC, id DESC
                """, (rs, rowNum) -> view(new DefinitionRow(
                rs.getLong("id"), rs.getString("name"), rs.getString("source_key"),
                rs.getString("join_key"), rs.getString("fields_json"),
                rs.getString("filters_json"), rs.getString("computed_fields_json"),
                rs.getLong("owner_id"), rs.getInt("shared") == 1,
                rs.getInt("status"), String.valueOf(rs.getTimestamp("updated_at")))),
                tenantId(), user.id());
    }

    public Long create(CustomReportDtos.SaveRequest request) {
        LoginUser user = CurrentUser.require();
        Validated validated = validate(request);
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sys_custom_report
                (id, tenant_id, name, source_key, join_key, fields_json, filters_json,
                 computed_fields_json, owner_id, shared, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId(), request.name().trim(), validated.source().key(),
                validated.joinKey(), json(validated.fields()), json(validated.filters()),
                json(validated.computedFields()), user.id(),
                Boolean.TRUE.equals(request.shared()) ? 1 : 0, validated.status());
        return id;
    }

    public void update(long id, CustomReportDtos.SaveRequest request) {
        DefinitionRow existing = require(id);
        requireOwner(existing);
        Validated validated = validate(request);
        jdbc.update("""
                UPDATE sys_custom_report
                   SET name = ?, source_key = ?, join_key = ?, fields_json = ?,
                       filters_json = ?, computed_fields_json = ?, shared = ?, status = ?,
                       updated_at = CURRENT_TIMESTAMP(3), version = version + 1
                 WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.name().trim(), validated.source().key(), validated.joinKey(),
                json(validated.fields()), json(validated.filters()),
                json(validated.computedFields()),
                Boolean.TRUE.equals(request.shared()) ? 1 : 0, validated.status(),
                id, tenantId());
    }

    public void delete(long id) {
        DefinitionRow existing = require(id);
        requireOwner(existing);
        jdbc.update("""
                UPDATE sys_custom_report
                   SET deleted_at = CURRENT_TIMESTAMP(3), version = version + 1
                 WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, tenantId());
    }

    public ReportDtos.ReportResult query(long id, CustomReportDtos.QueryRequest request) {
        DefinitionRow definition = requireVisible(id);
        Map<String, String> overrides = request.params() == null ? Map.of() : request.params();
        QueryPlan plan = plan(definition, overrides);
        int page = request.page() == null ? 1 : Math.max(request.page(), 1);
        int size = request.size() == null ? 20 : Math.min(Math.max(request.size(), 1), 200);
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + plan.from() + plan.where(),
                Long.class, plan.args().toArray());
        List<Object> pageArgs = new ArrayList<>(plan.args());
        pageArgs.add(size);
        pageArgs.add((page - 1) * size);
        List<List<Object>> rows = withComputed(jdbc.query(
                plan.select() + plan.from() + plan.where()
                        + " ORDER BY " + plan.orderBy() + " LIMIT ? OFFSET ?",
                (rs, rowNum) -> {
                    List<Object> values = new ArrayList<>();
                    for (int index = 1; index <= plan.columns().size(); index++) {
                        Object value = rs.getObject(index);
                        values.add(value == null ? "" : value);
                    }
                    return values;
                }, pageArgs.toArray()), plan);
        List<ReportDtos.ReportColumn> columns = new ArrayList<>();
        plan.columns().forEach(column -> columns.add(
                new ReportDtos.ReportColumn(column.key(), column.label())));
        plan.computed().forEach(computed -> columns.add(
                new ReportDtos.ReportColumn(computed.payload().key(),
                        computed.payload().label())));
        return new ReportDtos.ReportResult(columns, rows, total == null ? 0 : total,
                page, size);
    }

    public void export(long id, HttpServletResponse response) throws IOException {
        DefinitionRow definition = requireVisible(id);
        QueryPlan plan = plan(definition, Map.of());
        List<List<Object>> rows = withComputed(jdbc.query(
                plan.select() + plan.from() + plan.where()
                        + " ORDER BY " + plan.orderBy() + " LIMIT 10000",
                (rs, rowNum) -> {
                    List<Object> values = new ArrayList<>();
                    for (int index = 1; index <= plan.columns().size(); index++) {
                        Object value = rs.getObject(index);
                        values.add(value == null ? "" : value);
                    }
                    return values;
                }, plan.args().toArray()), plan);
        List<String> headers = new ArrayList<>();
        plan.columns().forEach(column -> headers.add(column.label()));
        plan.computed().forEach(computed -> headers.add(computed.payload().label()));
        ExcelExportUtil.write(response, definition.name() + ".xlsx", headers, rows);
    }

    private QueryPlan plan(DefinitionRow definition, Map<String, String> overrides) {
        CustomReportSourceRegistry.Source source = sources.get(definition.sourceKey());
        if (source == null) {
            throw BizException.badRequest("报表数据源不存在：" + definition.sourceKey());
        }
        List<CustomReportSourceRegistry.Join> joinList;
        try {
            joinList = sources.joins(definition.sourceKey(), definition.joinKey());
        } catch (IllegalArgumentException ex) {
            throw BizException.badRequest(ex.getMessage());
        }
        Map<String, CustomReportSourceRegistry.Column> available =
                sources.columns(definition.sourceKey(), definition.joinKey());
        List<String> fields = strings(definition.fieldsJson());
        List<CustomReportDtos.FilterPayload> filters = filters(definition.filtersJson());
        List<ParsedComputed> computed = parseComputed(
                computedFields(definition.computedJson()), fields, available);
        Set<String> filterFields = new HashSet<>();
        filters.forEach(filter -> filterFields.add(filter.field()));
        for (String key : overrides.keySet()) {
            if (!filterFields.contains(key)) {
                throw BizException.badRequest("不支持的报表筛选参数：" + key);
            }
        }

        List<CustomReportSourceRegistry.Column> columns = fields.stream()
                .map(available::get)
                .filter(column -> column != null)
                .toList();
        if (columns.isEmpty()) {
            throw BizException.badRequest("报表未配置有效字段");
        }
        String select = "SELECT " + String.join(", ", columns.stream()
                .map(column -> column.expression() + " AS `" + column.key() + "`").toList()) + " ";

        StringBuilder where = new StringBuilder(" WHERE " + source.tenantColumn() + " = ?");
        List<Object> args = new ArrayList<>();
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(source.extraWhere())) {
            where.append(" AND ").append(source.extraWhere());
        }
        for (CustomReportDtos.FilterPayload filter : filters) {
            CustomReportSourceRegistry.Column column = available.get(filter.field());
            if (column == null || !column.filterable()) {
                continue;
            }
            String value = overrides.getOrDefault(filter.field(), filter.value());
            if (!StringUtils.hasText(value)) {
                continue;
            }
            where.append(" AND ").append(column.expression()).append(' ')
                    .append(operatorSql(filter.operator())).append(" ?");
            args.add(filterValue(column, filter.operator(), value.trim()));
        }
        String from = " FROM " + source.from()
                + joinList.stream().map(item -> "\n" + item.from())
                        .collect(java.util.stream.Collectors.joining());
        return new QueryPlan(select, from, where.toString(),
                source.orderBy(), columns, computed, args);
    }

    private Validated validate(CustomReportDtos.SaveRequest request) {
        if (request == null || !StringUtils.hasText(request.name())) {
            throw BizException.badRequest("报表名称不能为空");
        }
        if (request.name().trim().length() > 100) {
            throw BizException.badRequest("报表名称不能超过 100 个字符");
        }
        CustomReportSourceRegistry.Source source = sources.get(request.sourceKey());
        if (source == null) {
            throw BizException.badRequest("报表数据源不存在");
        }
        String joinKey = StringUtils.hasText(request.joinKey())
                ? request.joinKey().trim() : null;
        if (joinKey != null) {
            try {
                sources.joins(source.key(), joinKey);
            } catch (IllegalArgumentException ex) {
                throw BizException.badRequest(ex.getMessage());
            }
        }
        Map<String, CustomReportSourceRegistry.Column> availableColumns =
                sources.columns(source.key(), joinKey);
        List<String> fields = request.fields() == null ? List.of() : request.fields();
        if (fields.isEmpty() || fields.size() > 20) {
            throw BizException.badRequest("请选择 1-20 个报表字段");
        }
        if (new HashSet<>(fields).size() != fields.size()) {
            throw BizException.badRequest("报表字段不能重复");
        }
        for (String key : fields) {
            if (!availableColumns.containsKey(key)) {
                throw BizException.badRequest("不支持的报表字段：" + key);
            }
        }
        List<CustomReportDtos.FilterPayload> filters = request.filters() == null
                ? List.of() : request.filters();
        if (filters.size() > 10) {
            throw BizException.badRequest("筛选条件不能超过 10 个");
        }
        List<CustomReportDtos.FilterPayload> normalized = new ArrayList<>();
        for (CustomReportDtos.FilterPayload filter : filters) {
            if (filter == null || !StringUtils.hasText(filter.field())) {
                throw BizException.badRequest("筛选字段不能为空");
            }
            CustomReportSourceRegistry.Column column = availableColumns.get(filter.field());
            if (column == null || !column.filterable()) {
                throw BizException.badRequest("不支持的筛选字段：" + filter.field());
            }
            String operator = filter.operator() == null ? "" : filter.operator().trim().toUpperCase();
            if (!CustomReportSourceRegistry.operators(column.type()).contains(operator)) {
                throw BizException.badRequest("不支持的筛选运算符：" + filter.operator());
            }
            if (!StringUtils.hasText(filter.value())) {
                throw BizException.badRequest("筛选值不能为空：" + column.label());
            }
            String value = filter.value().trim();
            filterValue(column, operator, value);
            normalized.add(new CustomReportDtos.FilterPayload(
                    filter.field(), operator, value));
        }
        int status = request.status() == null ? 1 : request.status();
        if (status != 0 && status != 1) {
            throw BizException.badRequest("报表状态不合法");
        }
        List<CustomReportDtos.ComputedFieldPayload> computed = request.computedFields() == null
                ? List.of() : request.computedFields();
        parseComputed(computed, fields, availableColumns);
        return new Validated(source, joinKey, fields, normalized, computed, status);
    }

    private List<ParsedComputed> parseComputed(
            List<CustomReportDtos.ComputedFieldPayload> computed, List<String> fields,
            Map<String, CustomReportSourceRegistry.Column> columns) {
        if (computed.isEmpty()) {
            return List.of();
        }
        if (computed.size() > 10) {
            throw BizException.badRequest("计算字段不能超过 10 个");
        }
        Set<String> numericFields = new HashSet<>();
        for (String key : fields) {
            CustomReportSourceRegistry.Column column = columns.get(key);
            if (column != null && "NUMBER".equals(column.type())) {
                numericFields.add(key);
            }
        }
        Set<String> usedKeys = new HashSet<>(fields);
        Set<String> available = new HashSet<>(numericFields);
        List<ParsedComputed> result = new ArrayList<>();
        for (CustomReportDtos.ComputedFieldPayload field : computed) {
            if (field == null || !StringUtils.hasText(field.key())
                    || !field.key().matches("[A-Za-z][A-Za-z0-9_]{0,30}")) {
                throw BizException.badRequest("计算字段标识不合法");
            }
            if (!StringUtils.hasText(field.label()) || field.label().trim().length() > 50) {
                throw BizException.badRequest("计算字段名称不能为空且不超过 50 个字符");
            }
            if (!usedKeys.add(field.key())) {
                throw BizException.badRequest("计算字段标识重复：" + field.key());
            }
            try {
                ComputedExpression.Node node = ComputedExpression.parse(
                        field.expression(), available);
                result.add(new ParsedComputed(field, node));
                available.add(field.key());
            } catch (IllegalArgumentException ex) {
                throw BizException.badRequest("计算字段 " + field.label() + " 表达式不合法："
                        + ex.getMessage());
            }
        }
        return result;
    }

    private List<List<Object>> withComputed(List<List<Object>> rows, QueryPlan plan) {
        if (plan.computed().isEmpty()) {
            return rows;
        }
        List<List<Object>> result = new ArrayList<>(rows.size());
        for (List<Object> row : rows) {
            Map<String, BigDecimal> values = new java.util.HashMap<>();
            for (int index = 0; index < plan.columns().size(); index++) {
                CustomReportSourceRegistry.Column column = plan.columns().get(index);
                Object value = row.get(index);
                if ("NUMBER".equals(column.type()) && value instanceof Number number) {
                    values.put(column.key(), new BigDecimal(number.toString()));
                }
            }
            List<Object> extended = new ArrayList<>(row);
            for (ParsedComputed computed : plan.computed()) {
                BigDecimal value = computed.node().eval(values);
                extended.add(value == null ? "" : value);
                if (value != null) {
                    values.put(computed.payload().key(), value);
                }
            }
            result.add(extended);
        }
        return result;
    }

    private Object filterValue(CustomReportSourceRegistry.Column column, String operator,
                               String value) {
        if ("CONTAINS".equals(operator)) {
            return "%" + value + "%";
        }
        try {
            return switch (column.type()) {
                case "NUMBER" -> new BigDecimal(value);
                case "DATE" -> LocalDate.parse(value);
                default -> value;
            };
        } catch (RuntimeException ex) {
            throw BizException.badRequest("筛选值格式不正确：" + column.label());
        }
    }

    private String operatorSql(String operator) {
        return switch (operator) {
            case "CONTAINS" -> "LIKE";
            case "GTE" -> ">=";
            case "LTE" -> "<=";
            default -> "=";
        };
    }

    private DefinitionRow require(long id) {
        List<DefinitionRow> rows = jdbc.query("""
                SELECT * FROM sys_custom_report
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new DefinitionRow(
                rs.getLong("id"), rs.getString("name"), rs.getString("source_key"),
                rs.getString("join_key"), rs.getString("fields_json"),
                rs.getString("filters_json"), rs.getString("computed_fields_json"),
                rs.getLong("owner_id"), rs.getInt("shared") == 1,
                rs.getInt("status"), String.valueOf(rs.getTimestamp("updated_at"))),
                id, tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("自定义报表不存在");
        }
        return rows.get(0);
    }

    private DefinitionRow requireVisible(long id) {
        DefinitionRow row = require(id);
        if (canView(row) && row.status() == 1) {
            return row;
        }
        throw BizException.notFound("自定义报表不存在或已停用");
    }

    private void requireOwner(DefinitionRow row) {
        if (!canManage(row)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权修改该自定义报表");
        }
    }

    private boolean canView(DefinitionRow row) {
        return row.shared() || canManage(row);
    }

    private boolean canManage(DefinitionRow row) {
        LoginUser user = CurrentUser.require();
        return java.util.Objects.equals(row.ownerId(), user.id())
                || (user.roles() != null && user.roles().contains("R_SUPER"));
    }

    private CustomReportDtos.DefinitionView view(DefinitionRow row) {
        CustomReportSourceRegistry.Source source = sources.get(row.sourceKey());
        List<CustomReportSourceRegistry.Join> joinList = sources.joins(row.sourceKey(), row.joinKey());
        Map<String, CustomReportSourceRegistry.Column> columns =
                sources.columns(row.sourceKey(), row.joinKey());
        List<CustomReportDtos.SourceColumnView> fields = new ArrayList<>();
        for (String key : strings(row.fieldsJson())) {
            CustomReportSourceRegistry.Column column = columns.get(key);
            if (column != null) {
                fields.add(new CustomReportDtos.SourceColumnView(
                        column.key(), column.label(), column.type(),
                        CustomReportSourceRegistry.operators(column.type())));
            }
        }
        return new CustomReportDtos.DefinitionView(row.id(), row.name(), row.sourceKey(),
                source == null ? row.sourceKey() : source.label(),
                row.joinKey(), joinList.isEmpty() ? null
                        : joinList.stream().map(CustomReportSourceRegistry.Join::label)
                                .collect(java.util.stream.Collectors.joining(" + ")), fields,
                filters(row.filtersJson()), computedFields(row.computedJson()),
                row.ownerId(), row.shared(), row.status(), row.updatedAt());
    }

    private List<CustomReportDtos.ComputedFieldPayload> computedFields(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return List.of(objectMapper.readValue(json,
                    CustomReportDtos.ComputedFieldPayload[].class));
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private List<String> strings(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return List.of(objectMapper.readValue(json, String[].class));
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private List<CustomReportDtos.FilterPayload> filters(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return List.of(objectMapper.readValue(json,
                    CustomReportDtos.FilterPayload[].class));
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException ex) {
            throw BizException.badRequest("报表配置无法序列化");
        }
    }

    private long tenantId() {
        return TenantContext.getOrDefault();
    }

    private record DefinitionRow(long id, String name, String sourceKey, String joinKey,
                                 String fieldsJson, String filtersJson, String computedJson,
                                 long ownerId, boolean shared, int status, String updatedAt) {
    }

    private record Validated(CustomReportSourceRegistry.Source source, String joinKey,
                             List<String> fields,
                             List<CustomReportDtos.FilterPayload> filters,
                             List<CustomReportDtos.ComputedFieldPayload> computedFields,
                             int status) {
    }

    private record ParsedComputed(CustomReportDtos.ComputedFieldPayload payload,
                                  ComputedExpression.Node node) {
    }

    private record QueryPlan(String select, String from, String where, String orderBy,
                             List<CustomReportSourceRegistry.Column> columns,
                             List<ParsedComputed> computed,
                             List<Object> args) {
    }
}
