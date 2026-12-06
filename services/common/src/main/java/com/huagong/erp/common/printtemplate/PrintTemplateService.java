package com.huagong.erp.common.printtemplate;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.ServiceTenantProperties;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tenant-scoped print templates with {{placeholder}} rendering. Template
 * content is stored as-is; substituted values are HTML-escaped.
 */
@Service
public class PrintTemplateService {

    static final Pattern PLACEHOLDER =
            Pattern.compile("\\{\\{\\s*([A-Za-z0-9_.-]+)\\s*}}");
    private static final int MAX_CONTENT_LENGTH = 200_000;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;
    private final ServiceTenantProperties tenantProperties;
    private final Set<String> ensured = ConcurrentHashMap.newKeySet();

    public PrintTemplateService(JdbcTemplate jdbc, IdGenerator ids,
                                ServiceTenantProperties tenantProperties) {
        this.jdbc = jdbc;
        this.ids = ids;
        this.tenantProperties = tenantProperties;
    }

    public List<PrintTemplateDtos.TemplateView> templates(String bizType) {
        ensureTable();
        String sql = "SELECT id, biz_type, code, name, content, status, created_at"
                + " FROM `" + table() + "` WHERE tenant_id = ? AND status <> 0";
        List<Object> args = new ArrayList<>();
        args.add(TenantContext.tenantId());
        if (StringUtils.hasText(bizType)) {
            sql += " AND biz_type = ?";
            args.add(bizType);
        }
        sql += " ORDER BY biz_type, code";
        return jdbc.query(sql, (rs, rowNum) -> new PrintTemplateDtos.TemplateView(
                String.valueOf(rs.getLong("id")), rs.getString("biz_type"),
                rs.getString("code"), rs.getString("name"), rs.getString("content"),
                rs.getInt("status"),
                format(rs.getObject("created_at", LocalDateTime.class))),
                args.toArray());
    }

    public PrintTemplateDtos.TemplateView template(long id) {
        ensureTable();
        return requireTemplate(id);
    }

    @Transactional
    public long createTemplate(PrintTemplateDtos.TemplateRequest request) {
        ensureTable();
        validateContent(request.content());
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM `" + table()
                        + "` WHERE tenant_id = ? AND biz_type = ? AND code = ?",
                Integer.class, TenantContext.tenantId(), request.bizType(),
                request.code());
        if (existing != null && existing > 0) {
            throw BizException.conflict("打印模板已存在: " + request.code());
        }
        long id = ids.next();
        jdbc.update("INSERT INTO `" + table() + "`"
                        + " (id, tenant_id, biz_type, code, name, content, status)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, TenantContext.tenantId(), request.bizType(), request.code(),
                request.name(), request.content(),
                request.status() == null ? 1 : request.status());
        return id;
    }

    @Transactional
    public void updateTemplate(long id, PrintTemplateDtos.TemplateRequest request) {
        ensureTable();
        requireTemplate(id);
        validateContent(request.content());
        int updated = jdbc.update("UPDATE `" + table() + "`"
                        + " SET biz_type = ?, code = ?, name = ?, content = ?, status = ?"
                        + " WHERE id = ? AND tenant_id = ?",
                request.bizType(), request.code(), request.name(), request.content(),
                request.status() == null ? 1 : request.status(),
                id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("打印模板不存在");
        }
    }

    @Transactional
    public void disableTemplate(long id) {
        ensureTable();
        int updated = jdbc.update("UPDATE `" + table() + "`"
                        + " SET status = 0 WHERE id = ? AND tenant_id = ?",
                id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("打印模板不存在");
        }
    }

    public PrintTemplateDtos.RenderResult render(long id, Map<String, String> data) {
        PrintTemplateDtos.TemplateView template = template(id);
        Set<String> missing = new LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(template.content());
        StringBuilder rendered = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = data.get(key);
            if (value == null) {
                missing.add(key);
                value = "";
            }
            matcher.appendReplacement(rendered,
                    Matcher.quoteReplacement(escapeHtml(value)));
        }
        matcher.appendTail(rendered);
        return new PrintTemplateDtos.RenderResult(rendered.toString(), List.copyOf(missing));
    }

    private PrintTemplateDtos.TemplateView requireTemplate(long id) {
        List<PrintTemplateDtos.TemplateView> rows = jdbc.query(
                "SELECT id, biz_type, code, name, content, status, created_at"
                        + " FROM `" + table() + "`"
                        + " WHERE id = ? AND tenant_id = ? AND status <> 0",
                (rs, rowNum) -> new PrintTemplateDtos.TemplateView(
                        String.valueOf(rs.getLong("id")), rs.getString("biz_type"),
                        rs.getString("code"), rs.getString("name"),
                        rs.getString("content"), rs.getInt("status"),
                        format(rs.getObject("created_at", LocalDateTime.class))),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("打印模板不存在");
        }
        return rows.get(0);
    }

    private void validateContent(String content) {
        if (!StringUtils.hasText(content)) {
            throw BizException.badRequest("模板内容不能为空");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw BizException.badRequest("模板内容超过 200000 字符");
        }
    }

    private String table() {
        String name = tenantProperties.requireServiceName();
        String prefix = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        if (!prefix.matches("[a-z][a-z0-9_]{0,40}")) {
            throw new IllegalStateException("invalid service name for print templates: " + name);
        }
        return prefix + "_print_template";
    }

    private void ensureTable() {
        String table = table();
        if (ensured.contains(table)) {
            return;
        }
        synchronized (ensured) {
            if (ensured.contains(table)) {
                return;
            }
            jdbc.execute("CREATE TABLE IF NOT EXISTS `" + table + "` ("
                    + " id BIGINT NOT NULL,"
                    + " tenant_id BIGINT NOT NULL,"
                    + " biz_type VARCHAR(50) NOT NULL,"
                    + " code VARCHAR(50) NOT NULL,"
                    + " name VARCHAR(100) NOT NULL,"
                    + " content MEDIUMTEXT NOT NULL,"
                    + " status TINYINT NOT NULL DEFAULT 1,"
                    + " created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),"
                    + " updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)"
                    + "   ON UPDATE CURRENT_TIMESTAMP(3),"
                    + " PRIMARY KEY (id),"
                    + " UNIQUE KEY uk_print_template (tenant_id, biz_type, code)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
                    + " COLLATE=utf8mb4_0900_ai_ci");
            ensured.add(table);
        }
    }

    private static String escapeHtml(String value) {
        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }

    private static String format(LocalDateTime time) {
        return time == null ? null : TIME.format(time);
    }
}
