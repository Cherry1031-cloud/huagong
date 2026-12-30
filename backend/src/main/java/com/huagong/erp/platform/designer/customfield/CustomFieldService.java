package com.huagong.erp.platform.designer.customfield;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Tenant-scoped custom field definitions and values (monolith). */
@Service
@RequiredArgsConstructor
public class CustomFieldService {

    public static final Set<String> TYPES =
            Set.of("TEXT", "NUMBER", "DATE", "SELECT", "BOOLEAN");

    /** Permission prefix of each table-backed entity type. */
    private static final Map<String, String> ENTITY_PERMISSIONS = Map.ofEntries(
            Map.entry("CUSTOMER", "crm:customer"),
            Map.entry("CONTACT", "crm:customer"),
            Map.entry("CONTRACT", "sal:contract"),
            Map.entry("QUOTATION", "sal:quotation"),
            Map.entry("PURCHASE_ORDER", "pur:order"),
            Map.entry("SALES_RETURN", "sal:return"),
            Map.entry("PURCHASE_RETURN", "pur:return"),
            Map.entry("INVOICE", "fin:invoice"),
            Map.entry("EXPENSE", "fin:expense"),
            Map.entry("AFTER_SALE", "sal:aftersale"),
            Map.entry("EMPLOYEE", "hr:employee"),
            Map.entry("QUALITY", "qua:inspection"),
            Map.entry("PAYMENT", "fin:payable"),
            Map.entry("PRODUCT", "inv:product"),
            Map.entry("SUPPLIER", "pur:supplier"),
            Map.entry("APPROVAL", "approval"));

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final com.huagong.erp.platform.auth.security.BizRecordGuard bizRecordGuard;

    public List<CustomFieldDtos.DefinitionView> definitions(String entityType) {
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM sys_custom_field_definition
                WHERE tenant_id = ? AND status <> 0
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId());
        if (StringUtils.hasText(entityType)) {
            sql.append(" AND entity_type = ?");
            args.add(entityType.trim().toUpperCase(Locale.ROOT));
        }
        sql.append(" ORDER BY entity_type, sort, id");
        return jdbc.query(sql.toString(), (rs, rowNum) -> new CustomFieldDtos.DefinitionView(
                String.valueOf(rs.getLong("id")), rs.getString("entity_type"),
                rs.getString("field_key"), rs.getString("label"),
                rs.getString("field_type"), readOptions(rs.getString("options_json")),
                rs.getInt("required_flag") == 1, rs.getInt("sort"),
                rs.getInt("status")), args.toArray());
    }

    @Transactional
    public long createDefinition(CustomFieldDtos.DefinitionRequest request) {
        Long tenantId = tenantId();
        String entityType = normalizeEntityType(request.entityType());
        String fieldKey = request.fieldKey().trim();
        String fieldType = normalizeType(request.fieldType());
        List<String> options = validateOptions(fieldType, request.options());
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_custom_field_definition
                WHERE tenant_id = ? AND entity_type = ? AND field_key = ?
                """, Integer.class, tenantId, entityType, fieldKey);
        if (existing != null && existing > 0) {
            throw BizException.conflict("自定义字段已存在: " + fieldKey);
        }
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sys_custom_field_definition
                    (id, tenant_id, entity_type, field_key, label, field_type,
                     options_json, required_flag, sort, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, entityType, fieldKey, request.label().trim(),
                fieldType, writeOptions(options),
                Boolean.TRUE.equals(request.required()) ? 1 : 0,
                request.sort() == null ? 0 : request.sort(),
                request.status() == null ? 1 : request.status());
        return id;
    }

    @Transactional
    public void updateDefinition(long id, CustomFieldDtos.DefinitionUpdateRequest request) {
        DefinitionRecord current = requireDefinition(id);
        List<String> options = validateOptions(current.fieldType(), request.options());
        int updated = jdbc.update("""
                UPDATE sys_custom_field_definition
                SET label = ?, options_json = ?, required_flag = ?, sort = ?, status = ?
                WHERE id = ? AND tenant_id = ?
                """, request.label().trim(), writeOptions(options),
                Boolean.TRUE.equals(request.required()) ? 1 : 0,
                request.sort() == null ? current.sort() : request.sort(),
                request.status() == null ? current.status() : request.status(),
                id, tenantId());
        if (updated == 0) {
            throw BizException.notFound("自定义字段不存在");
        }
    }

    /** Hard delete: definitions are configuration, values go with them. */
    @Transactional
    public void deleteDefinition(long id) {
        DefinitionRecord current = requireDefinition(id);
        jdbc.update("DELETE FROM sys_custom_field_value"
                + " WHERE tenant_id = ? AND entity_type = ? AND field_key = ?",
                tenantId(), current.entityType(), current.fieldKey());
        jdbc.update("DELETE FROM sys_custom_field_definition WHERE id = ? AND tenant_id = ?",
                id, tenantId());
    }

    public CustomFieldDtos.ValuesView values(String entityType, String entityId) {
        String type = normalizeEntityType(entityType);
        assertEntityAccess(type, entityId, false);
        Map<String, String> values = new LinkedHashMap<>();
        jdbc.query("""
                SELECT field_key, value_text FROM sys_custom_field_value
                WHERE tenant_id = ? AND entity_type = ? AND entity_id = ?
                """, rs -> {
                    values.put(rs.getString("field_key"), rs.getString("value_text"));
                }, tenantId(), type, entityId);
        return new CustomFieldDtos.ValuesView(type, entityId, values);
    }

    @Transactional
    public void saveValues(CustomFieldDtos.ValuesRequest request) {
        Long tenantId = tenantId();
        String entityType = normalizeEntityType(request.entityType());
        assertEntityAccess(entityType, request.entityId(), true);
        List<DefinitionRecord> active = jdbc.query("""
                SELECT * FROM sys_custom_field_definition
                WHERE tenant_id = ? AND entity_type = ? AND status = 1
                """, (rs, rowNum) -> record(rs.getLong("id"), rs.getString("entity_type"),
                rs.getString("field_key"), rs.getString("field_type"),
                readOptions(rs.getString("options_json")),
                rs.getInt("required_flag") == 1, rs.getInt("sort"),
                rs.getInt("status")), tenantId, entityType);
        Map<String, DefinitionRecord> byKey = new LinkedHashMap<>();
        active.forEach(definition -> byKey.put(definition.fieldKey(), definition));

        Map<String, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : request.values().entrySet()) {
            DefinitionRecord definition = byKey.get(entry.getKey());
            if (definition == null) {
                throw BizException.badRequest("自定义字段未定义或已停用: " + entry.getKey());
            }
            normalized.put(entry.getKey(), validateValue(definition, entry.getValue()));
        }
        for (DefinitionRecord definition : active) {
            if (definition.required()
                    && !StringUtils.hasText(normalized.get(definition.fieldKey()))) {
                throw BizException.badRequest("自定义字段为必填: " + definition.fieldKey());
            }
        }

        jdbc.update("DELETE FROM sys_custom_field_value"
                        + " WHERE tenant_id = ? AND entity_type = ? AND entity_id = ?",
                tenantId, entityType, request.entityId());
        for (Map.Entry<String, String> entry : normalized.entrySet()) {
            if (!StringUtils.hasText(entry.getValue())) {
                continue;
            }
            jdbc.update("""
                    INSERT INTO sys_custom_field_value
                        (id, tenant_id, entity_type, entity_id, field_key, value_text)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, IdWorker.getId(), tenantId, entityType, request.entityId(),
                    entry.getKey(), entry.getValue());
        }
    }

    private DefinitionRecord requireDefinition(long id) {
        List<DefinitionRecord> rows = jdbc.query("""
                SELECT * FROM sys_custom_field_definition
                WHERE id = ? AND tenant_id = ?
                """, (rs, rowNum) -> record(rs.getLong("id"), rs.getString("entity_type"),
                rs.getString("field_key"), rs.getString("field_type"),
                readOptions(rs.getString("options_json")),
                rs.getInt("required_flag") == 1, rs.getInt("sort"),
                rs.getInt("status")), id, tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("自定义字段不存在");
        }
        return rows.get(0);
    }

    private DefinitionRecord record(long id, String entityType, String fieldKey,
                                    String fieldType, List<String> options,
                                    boolean required, int sort, int status) {
        return new DefinitionRecord(id, entityType, fieldKey, fieldType, options,
                required, sort, status);
    }

    private void assertEntityAccess(String entityType, String entityId, boolean write) {
        String prefix = ENTITY_PERMISSIONS.get(entityType);
        if (prefix == null) {
            if (!com.huagong.erp.platform.auth.security.PermissionChecker
                    .has("system:custom-field:manage")) {
                throw new BizException(com.huagong.erp.common.exception.ErrorCode.FORBIDDEN, "无权访问该自定义字段");
            }
        } else if (write) {
            if (!com.huagong.erp.platform.auth.security.PermissionChecker
                    .hasAny(prefix + ":create", prefix + ":update")) {
                throw new BizException(com.huagong.erp.common.exception.ErrorCode.FORBIDDEN, "无权修改该自定义字段");
            }
        } else if (!com.huagong.erp.platform.auth.security.PermissionChecker
                .has(prefix + ":query")) {
            throw new BizException(com.huagong.erp.common.exception.ErrorCode.FORBIDDEN, "无权查看该自定义字段");
        }
        Long id;
        try {
            id = Long.valueOf(entityId);
        } catch (NumberFormatException ex) {
            throw BizException.badRequest("业务记录 ID 不合法");
        }
        bizRecordGuard.assertAccess(entityType, id);
    }

    private String normalizeEntityType(String entityType) {
        String value = entityType == null ? "" : entityType.trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z][A-Z0-9_]{0,49}")) {
            throw BizException.badRequest("实体类型不合法: " + entityType);
        }
        return value;
    }

    private String normalizeType(String fieldType) {
        String type = fieldType == null ? "" : fieldType.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(type)) {
            throw BizException.badRequest("不支持的自定义字段类型: " + fieldType);
        }
        return type;
    }

    private List<String> validateOptions(String fieldType, List<String> options) {
        List<String> cleaned = new ArrayList<>();
        if (options != null) {
            for (String option : options) {
                if (StringUtils.hasText(option)) {
                    cleaned.add(option.trim());
                }
            }
        }
        if ("SELECT".equals(fieldType) && cleaned.isEmpty()) {
            throw BizException.badRequest("SELECT 类型必须提供选项");
        }
        return cleaned;
    }

    private String validateValue(DefinitionRecord definition, String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.trim();
        switch (definition.fieldType()) {
            case "NUMBER" -> {
                try {
                    new BigDecimal(trimmed);
                } catch (NumberFormatException ex) {
                    throw BizException.badRequest(
                            "自定义字段必须为数字: " + definition.fieldKey());
                }
            }
            case "DATE" -> {
                try {
                    LocalDate.parse(trimmed);
                } catch (RuntimeException ex) {
                    throw BizException.badRequest(
                            "自定义字段必须为日期(yyyy-MM-dd): " + definition.fieldKey());
                }
            }
            case "BOOLEAN" -> {
                if (!"true".equalsIgnoreCase(trimmed) && !"false".equalsIgnoreCase(trimmed)) {
                    throw BizException.badRequest(
                            "自定义字段必须为 true/false: " + definition.fieldKey());
                }
            }
            case "SELECT" -> {
                if (!definition.options().contains(trimmed)) {
                    throw BizException.badRequest(
                            "自定义字段值不在选项中: " + definition.fieldKey());
                }
            }
            default -> {
                if (trimmed.length() > 2000) {
                    throw BizException.badRequest(
                            "自定义字段长度超过 2000: " + definition.fieldKey());
                }
            }
        }
        return trimmed;
    }

    private Long tenantId() {
        return TenantContext.getOrDefault();
    }

    private String writeOptions(List<String> options) {
        return options.isEmpty() ? null : objectMapper.writeValueAsString(options);
    }

    private List<String> readOptions(String value) {
        if (!StringUtils.hasText(value)) {
            return List.of();
        }
        return List.of(objectMapper.readValue(value, String[].class));
    }

    private record DefinitionRecord(long id, String entityType, String fieldKey,
                                    String fieldType, List<String> options,
                                    boolean required, int sort, int status) {
    }
}
