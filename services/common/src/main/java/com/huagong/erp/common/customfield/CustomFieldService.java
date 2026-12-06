package com.huagong.erp.common.customfield;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.ServiceTenantProperties;
import com.huagong.erp.common.tenant.TenantContext;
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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tenant-scoped custom field definitions and values. Tables are created on
 * first use in the routed database (shared or per-tenant schema), following
 * the same pattern as the outbox tables.
 */
@Service
public class CustomFieldService {

    public static final Set<String> TYPES =
            Set.of("TEXT", "NUMBER", "DATE", "SELECT", "BOOLEAN");

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;
    private final ServiceTenantProperties tenantProperties;
    private final ObjectMapper json;
    private final Set<String> ensured = ConcurrentHashMap.newKeySet();

    public CustomFieldService(JdbcTemplate jdbc, IdGenerator ids,
                              ServiceTenantProperties tenantProperties, ObjectMapper json) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.tenantProperties = tenantProperties;
        this.json = json;
    }

    public List<CustomFieldDtos.DefinitionView> definitions(String entityType) {
        ensureTables();
        String sql = "SELECT * FROM `" + definitionTable() + "` WHERE tenant_id = ?"
                + " AND status <> 0";
        List<Object> args = new ArrayList<>();
        args.add(TenantContext.tenantId());
        if (StringUtils.hasText(entityType)) {
            sql += " AND entity_type = ?";
            args.add(entityType);
        }
        sql += " ORDER BY entity_type, field_key";
        return jdbc.query(sql, (rs, rowNum) -> new CustomFieldDtos.DefinitionView(
                String.valueOf(rs.getLong("id")), rs.getString("entity_type"),
                rs.getString("field_key"), rs.getString("label"),
                rs.getString("field_type"), readOptions(rs.getString("options_json")),
                rs.getInt("required_flag") == 1, rs.getInt("status")),
                args.toArray());
    }

    @Transactional
    public long createDefinition(CustomFieldDtos.DefinitionRequest request) {
        ensureTables();
        String fieldType = normalizeType(request.fieldType());
        List<String> options = validateOptions(fieldType, request.options());
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM `" + definitionTable()
                        + "` WHERE tenant_id = ? AND entity_type = ? AND field_key = ?",
                Integer.class, TenantContext.tenantId(), request.entityType(),
                request.fieldKey());
        if (existing != null && existing > 0) {
            throw BizException.conflict("自定义字段已存在: " + request.fieldKey());
        }
        long id = ids.next();
        jdbc.update("INSERT INTO `" + definitionTable() + "`"
                        + " (id, tenant_id, entity_type, field_key, label, field_type,"
                        + " options_json, required_flag, status)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, TenantContext.tenantId(), request.entityType(), request.fieldKey(),
                request.label(), fieldType, writeOptions(options),
                Boolean.TRUE.equals(request.required()) ? 1 : 0,
                request.status() == null ? 1 : request.status());
        return id;
    }

    @Transactional
    public void updateDefinition(long id, CustomFieldDtos.DefinitionUpdateRequest request) {
        ensureTables();
        DefinitionRecord current = requireDefinition(id);
        String fieldType = current.fieldType();
        List<String> options = validateOptions(fieldType, request.options());
        int updated = jdbc.update("UPDATE `" + definitionTable() + "`"
                        + " SET label = ?, options_json = ?, required_flag = ?, status = ?"
                        + " WHERE id = ? AND tenant_id = ?",
                request.label(), writeOptions(options),
                Boolean.TRUE.equals(request.required()) ? 1 : 0,
                request.status() == null ? current.status() : request.status(),
                id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("自定义字段不存在");
        }
    }

    @Transactional
    public void disableDefinition(long id) {
        ensureTables();
        int updated = jdbc.update("UPDATE `" + definitionTable() + "`"
                        + " SET status = 0 WHERE id = ? AND tenant_id = ?",
                id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("自定义字段不存在");
        }
    }

    public CustomFieldDtos.ValuesView values(String entityType, String entityId) {
        ensureTables();
        Map<String, String> values = new LinkedHashMap<>();
        jdbc.query("SELECT field_key, value_text FROM `" + valueTable() + "`"
                        + " WHERE tenant_id = ? AND entity_type = ? AND entity_id = ?",
                rs -> {
                    values.put(rs.getString("field_key"), rs.getString("value_text"));
                }, TenantContext.tenantId(), entityType, entityId);
        return new CustomFieldDtos.ValuesView(entityType, entityId, values);
    }

    @Transactional
    public void saveValues(CustomFieldDtos.ValuesRequest request) {
        ensureTables();
        Map<String, DefinitionRecord> active = new LinkedHashMap<>();
        jdbc.query("SELECT * FROM `" + definitionTable() + "`"
                        + " WHERE tenant_id = ? AND entity_type = ? AND status = 1",
                rs -> {
                    DefinitionRecord definition = new DefinitionRecord(rs.getLong("id"),
                            rs.getString("field_key"), rs.getString("field_type"),
                            readOptions(rs.getString("options_json")),
                            rs.getInt("required_flag") == 1, rs.getInt("status"));
                    active.put(definition.fieldKey(), definition);
                }, TenantContext.tenantId(), request.entityType());

        Map<String, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : request.values().entrySet()) {
            DefinitionRecord definition = active.get(entry.getKey());
            if (definition == null) {
                throw BizException.badRequest("自定义字段未定义或已停用: " + entry.getKey());
            }
            normalized.put(entry.getKey(),
                    validateValue(definition, entry.getValue()));
        }
        for (DefinitionRecord definition : active.values()) {
            if (definition.required()
                    && !StringUtils.hasText(normalized.get(definition.fieldKey()))) {
                throw BizException.badRequest("自定义字段为必填: " + definition.fieldKey());
            }
        }

        jdbc.update("DELETE FROM `" + valueTable() + "`"
                        + " WHERE tenant_id = ? AND entity_type = ? AND entity_id = ?",
                TenantContext.tenantId(), request.entityType(), request.entityId());
        for (Map.Entry<String, String> entry : normalized.entrySet()) {
            if (!StringUtils.hasText(entry.getValue())) {
                continue;
            }
            jdbc.update("INSERT INTO `" + valueTable() + "`"
                            + " (id, tenant_id, entity_type, entity_id, field_key, value_text)"
                            + " VALUES (?, ?, ?, ?, ?, ?)",
                    ids.next(), TenantContext.tenantId(), request.entityType(),
                    request.entityId(), entry.getKey(), entry.getValue());
        }
    }

    private DefinitionRecord requireDefinition(long id) {
        List<DefinitionRecord> rows = jdbc.query("SELECT * FROM `" + definitionTable()
                        + "` WHERE id = ? AND tenant_id = ? AND status <> 0",
                (rs, rowNum) -> new DefinitionRecord(rs.getLong("id"),
                        rs.getString("field_key"), rs.getString("field_type"),
                        readOptions(rs.getString("options_json")),
                        rs.getInt("required_flag") == 1, rs.getInt("status")),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("自定义字段不存在");
        }
        return rows.get(0);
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

    private String definitionTable() {
        return tablePrefix() + "_custom_field_definition";
    }

    private String valueTable() {
        return tablePrefix() + "_custom_field_value";
    }

    private String tablePrefix() {
        String name = tenantProperties.requireServiceName();
        String prefix = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        if (!prefix.matches("[a-z][a-z0-9_]{0,40}")) {
            throw new IllegalStateException("invalid service name for custom fields: " + name);
        }
        return prefix;
    }

    private void ensureTables() {
        String def = definitionTable();
        if (ensured.contains(def)) {
            return;
        }
        synchronized (ensured) {
            if (ensured.contains(def)) {
                return;
            }
            jdbc.execute("CREATE TABLE IF NOT EXISTS `" + def + "` ("
                    + " id BIGINT NOT NULL,"
                    + " tenant_id BIGINT NOT NULL,"
                    + " entity_type VARCHAR(50) NOT NULL,"
                    + " field_key VARCHAR(50) NOT NULL,"
                    + " label VARCHAR(100) NOT NULL,"
                    + " field_type VARCHAR(20) NOT NULL,"
                    + " options_json TEXT NULL,"
                    + " required_flag TINYINT NOT NULL DEFAULT 0,"
                    + " status TINYINT NOT NULL DEFAULT 1,"
                    + " created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),"
                    + " updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)"
                    + "   ON UPDATE CURRENT_TIMESTAMP(3),"
                    + " PRIMARY KEY (id),"
                    + " UNIQUE KEY uk_custom_field_def"
                    + "   (tenant_id, entity_type, field_key)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
                    + " COLLATE=utf8mb4_0900_ai_ci");
            jdbc.execute("CREATE TABLE IF NOT EXISTS `" + valueTable() + "` ("
                    + " id BIGINT NOT NULL,"
                    + " tenant_id BIGINT NOT NULL,"
                    + " entity_type VARCHAR(50) NOT NULL,"
                    + " entity_id VARCHAR(64) NOT NULL,"
                    + " field_key VARCHAR(50) NOT NULL,"
                    + " value_text TEXT NULL,"
                    + " updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)"
                    + "   ON UPDATE CURRENT_TIMESTAMP(3),"
                    + " PRIMARY KEY (id),"
                    + " UNIQUE KEY uk_custom_field_value"
                    + "   (tenant_id, entity_type, entity_id, field_key)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
                    + " COLLATE=utf8mb4_0900_ai_ci");
            ensured.add(def);
        }
    }

    private String writeOptions(List<String> options) {
        return options.isEmpty() ? null : json.writeValueAsString(options);
    }

    private List<String> readOptions(String value) {
        if (!StringUtils.hasText(value)) {
            return List.of();
        }
        String[] parsed = json.readValue(value, String[].class);
        return List.of(parsed);
    }

    private record DefinitionRecord(long id, String fieldKey, String fieldType,
                                    List<String> options, boolean required, int status) {
    }
}
