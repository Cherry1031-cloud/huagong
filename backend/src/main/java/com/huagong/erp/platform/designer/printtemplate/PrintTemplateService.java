package com.huagong.erp.platform.designer.printtemplate;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tenant-scoped print templates. Content is HTML with {{placeholder}}
 * substitution; substituted values are HTML-escaped.
 */
@Service
@RequiredArgsConstructor
public class PrintTemplateService {

    static final Pattern PLACEHOLDER =
            Pattern.compile("\\{\\{\\s*([A-Za-z0-9_.-]+)\\s*}}");
    private static final int MAX_CONTENT_LENGTH = 200_000;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final PdfRenderService pdf;

    public List<PrintTemplateDtos.TemplateView> templates(String bizType) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, biz_type, code, name, content, status, created_at, updated_at
                FROM sys_print_template WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId());
        if (StringUtils.hasText(bizType)) {
            sql.append(" AND biz_type = ?");
            args.add(bizType.trim().toUpperCase(Locale.ROOT));
        }
        sql.append(" ORDER BY biz_type, code");
        return jdbc.query(sql.toString(), (rs, rowNum) -> view(rs.getLong("id"),
                rs.getString("biz_type"), rs.getString("code"), rs.getString("name"),
                rs.getString("content"), rs.getInt("status"),
                rs.getObject("created_at", LocalDateTime.class),
                rs.getObject("updated_at", LocalDateTime.class)), args.toArray());
    }

    public PrintTemplateDtos.TemplateView template(long id) {
        return requireTemplate(id);
    }

    @Transactional
    public long createTemplate(PrintTemplateDtos.TemplateRequest request) {
        validateContent(request.content());
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_print_template
                WHERE tenant_id = ? AND biz_type = ? AND code = ?
                """, Integer.class, tenantId(), normalizeBizType(request.bizType()),
                request.code().trim());
        if (existing != null && existing > 0) {
            throw BizException.conflict("打印模板已存在: " + request.code());
        }
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sys_print_template
                    (id, tenant_id, biz_type, code, name, content, status)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId(), normalizeBizType(request.bizType()),
                request.code().trim(), request.name().trim(), request.content(),
                request.status() == null ? 1 : request.status());
        return id;
    }

    @Transactional
    public void updateTemplate(long id, PrintTemplateDtos.TemplateRequest request) {
        requireTemplate(id);
        validateContent(request.content());
        Integer conflict = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_print_template
                WHERE tenant_id = ? AND biz_type = ? AND code = ? AND id <> ?
                """, Integer.class, tenantId(), normalizeBizType(request.bizType()),
                request.code().trim(), id);
        if (conflict != null && conflict > 0) {
            throw BizException.conflict("打印模板已存在: " + request.code());
        }
        jdbc.update("""
                UPDATE sys_print_template
                SET biz_type = ?, code = ?, name = ?, content = ?, status = ?
                WHERE id = ? AND tenant_id = ?
                """, normalizeBizType(request.bizType()), request.code().trim(),
                request.name().trim(), request.content(),
                request.status() == null ? 1 : request.status(), id, tenantId());
    }

    @Transactional
    public void deleteTemplate(long id) {
        requireTemplate(id);
        jdbc.update("DELETE FROM sys_print_template WHERE id = ? AND tenant_id = ?",
                id, tenantId());
    }

    public PrintTemplateDtos.RenderResult render(long id, Map<String, String> data) {
        PrintTemplateDtos.TemplateView template = requireTemplate(id);
        Set<String> missing = new LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(template.content());
        StringBuilder rendered = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = data == null ? null : data.get(key);
            if (value == null) {
                missing.add(key);
                value = "";
            }
            matcher.appendReplacement(rendered,
                    Matcher.quoteReplacement(escapeHtml(value)));
        }
        matcher.appendTail(rendered);
        return new PrintTemplateDtos.RenderResult(rendered.toString(),
                List.copyOf(missing));
    }

    public void renderPdf(long id, Map<String, String> data, String watermark,
                          HttpServletResponse response) throws IOException {
        PrintTemplateDtos.TemplateView template = requireTemplate(id);
        PrintTemplateDtos.RenderResult rendered = render(id, data);
        pdf.render(rendered.html(), template.name() + ".pdf", watermark, response);
    }

    public void renderPdfBatch(PrintTemplateDtos.BatchPdfRequest request,
                               HttpServletResponse response) throws IOException {
        PrintTemplateDtos.TemplateView template = requireTemplate(request.templateId());
        String prefix = StringUtils.hasText(request.filenamePrefix())
                ? request.filenamePrefix().replaceAll("[\\\\/:*?\"<>|\\s]", "_")
                : template.code();
        response.setContentType("application/zip");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String encoded = URLEncoder.encode(prefix + ".zip", StandardCharsets.UTF_8)
                .replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=UTF-8''" + encoded);
        try (java.util.zip.ZipOutputStream zip =
                     new java.util.zip.ZipOutputStream(response.getOutputStream())) {
            int index = 1;
            for (Map<String, String> record : request.records()) {
                PrintTemplateDtos.RenderResult rendered = render(request.templateId(), record);
                byte[] bytes = pdf.renderBytes(rendered.html(), request.watermark());
                String name = prefix + "-" + index + ".pdf";
                zip.putNextEntry(new java.util.zip.ZipEntry(name));
                zip.write(bytes);
                zip.closeEntry();
                index++;
            }
            zip.finish();
        }
        response.flushBuffer();
    }

    private PrintTemplateDtos.TemplateView requireTemplate(long id) {
        List<PrintTemplateDtos.TemplateView> rows = jdbc.query("""
                SELECT id, biz_type, code, name, content, status, created_at, updated_at
                FROM sys_print_template WHERE id = ? AND tenant_id = ?
                """, (rs, rowNum) -> view(rs.getLong("id"), rs.getString("biz_type"),
                rs.getString("code"), rs.getString("name"), rs.getString("content"),
                rs.getInt("status"), rs.getObject("created_at", LocalDateTime.class),
                rs.getObject("updated_at", LocalDateTime.class)), id, tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("打印模板不存在");
        }
        return rows.get(0);
    }

    private PrintTemplateDtos.TemplateView view(long id, String bizType, String code,
                                                String name, String content, int status,
                                                LocalDateTime createdAt,
                                                LocalDateTime updatedAt) {
        return new PrintTemplateDtos.TemplateView(String.valueOf(id), bizType, code,
                name, content, status, format(createdAt), format(updatedAt));
    }

    private String normalizeBizType(String bizType) {
        String value = bizType == null ? "" : bizType.trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z][A-Z0-9_]{0,49}")) {
            throw BizException.badRequest("业务类型不合法: " + bizType);
        }
        return value;
    }

    private void validateContent(String content) {
        if (!StringUtils.hasText(content)) {
            throw BizException.badRequest("模板内容不能为空");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw BizException.badRequest("模板内容超过 200000 字符");
        }
    }

    private Long tenantId() {
        return TenantContext.getOrDefault();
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
