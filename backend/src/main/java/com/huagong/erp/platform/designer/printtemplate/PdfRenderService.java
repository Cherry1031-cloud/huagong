package com.huagong.erp.platform.designer.printtemplate;

import com.huagong.erp.common.exception.BizException;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/** Renders print-template HTML to a server-side PDF (A4, CJK font aware). */
@Service
public class PdfRenderService {

    private static final Pattern NON_ASCII = Pattern.compile("[^\\x00-\\x7F]");

    private final String configuredFont;

    public PdfRenderService(@Value("${app.print.pdf.font-path:}") String configuredFont) {
        this.configuredFont = configuredFont == null ? "" : configuredFont.trim();
    }

    public void render(String html, String filename, HttpServletResponse response)
            throws IOException {
        render(html, filename, null, response);
    }

    public void render(String html, String filename, String watermark, HttpServletResponse response)
            throws IOException {
        byte[] pdf = renderBytes(html, watermark);
        response.setContentType("application/pdf");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=UTF-8''" + encoded);
        response.setContentLength(pdf.length);
        response.getOutputStream().write(pdf);
        response.flushBuffer();
    }

    public byte[] renderBytes(String html, String watermark) {
        File font = resolveFont();
        if (font == null && NON_ASCII.matcher(html).find()) {
            throw BizException.badRequest("未配置中文字体，无法生成中文 PDF：app.print.pdf.font-path");
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PdfRendererBuilder builder = new PdfRendererBuilder();
        builder.useFastMode();
        builder.withHtmlContent(wrap(html, font != null, watermark), "template://print");
        if (font != null) {
            try {
                builder.useFont(font, "PrintCJK");
            } catch (RuntimeException ex) {
                throw BizException.badRequest("PDF 字体加载失败：" + ex.getMessage());
            }
        }
        builder.toStream(output);
        try {
            builder.run();
        } catch (Exception ex) {
            throw BizException.badRequest("PDF 渲染失败：" + ex.getMessage());
        }
        return output.toByteArray();
    }

    private String wrap(String html, boolean hasFont, String watermark) {
        String family = hasFont ? "'PrintCJK', sans-serif" : "sans-serif";
        String watermarkStyle = !StringUtils.hasText(watermark) ? ""
                : """
                  .watermark {
                    position: fixed; top: 42%%; left: 8%%; right: 8%%;
                    text-align: center; transform: rotate(-24deg);
                    font-size: 52pt; font-weight: 700; color: rgba(0,0,0,0.08);
                    letter-spacing: 6pt;
                  }
                  """;
        String watermarkTag = !StringUtils.hasText(watermark) ? ""
                : "<div class=\"watermark\">" + escape(watermark) + "</div>";
        return """
                <!DOCTYPE html>
                <html><head><meta charset="UTF-8"/>
                <style>
                  @page { size: A4; margin: 16mm; }
                  body { font-family: %s; font-size: 12pt; color: #111; }
                  table { border-collapse: collapse; width: 100%%; }
                  th, td { border: 1px solid #444; padding: 4px 6px; }
                  h1, h2, h3 { font-weight: 600; }
                  %s
                </style></head><body>%s%s</body></html>
                """.formatted(family, watermarkStyle, watermarkTag, html);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private File resolveFont() {
        List<String> candidates = new java.util.ArrayList<>();
        if (StringUtils.hasText(configuredFont)) {
            candidates.add(configuredFont);
        }
        candidates.add("C:/Windows/Fonts/simhei.ttf");
        candidates.add("C:/Windows/Fonts/Deng.ttf");
        candidates.add("/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf");
        candidates.add("/usr/share/fonts/truetype/wqy/wqy-microhei.ttf");
        for (String candidate : candidates) {
            Path path = Path.of(candidate);
            String name = path.getFileName().toString().toLowerCase();
            if (!Files.isRegularFile(path) || name.endsWith(".ttc")) {
                continue;
            }
            return path.toFile();
        }
        return null;
    }
}
