package com.huagong.erp.platform.file.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.file.config.FileProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Upload gate: extension whitelist, magic-byte/extension consistency and an
 * optional ClamAV INSTREAM scan. When ClamAV is configured but unreachable,
 * uploads fail closed.
 */
@Slf4j
@Service
public class FileScanService {

    private static final Set<String> BLOCKED = Set.of(
            "exe", "dll", "bat", "cmd", "sh", "ps1", "js", "mjs", "jar", "class",
            "html", "htm", "svg", "vbs", "com", "scr", "msi", "php", "jsp", "asp", "aspx");

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a};
    private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
    private static final byte[] GIF = {'G', 'I', 'F', '8'};
    private static final byte[] PDF = {'%', 'P', 'D', 'F'};
    private static final byte[] ZIP = {'P', 'K', 0x03, 0x04};
    private static final byte[] OLE = {(byte) 0xd0, (byte) 0xcf, 0x11, (byte) 0xe0,
            (byte) 0xa1, (byte) 0xb1, 0x1a, (byte) 0xe1};
    private static final byte[] RIFF = {'R', 'I', 'F', 'F'};
    private static final byte[] WEBP = {'W', 'E', 'B', 'P'};

    private static final List<String> IMAGE = List.of("jpg", "jpeg", "png", "gif", "webp");
    private static final List<String> OFFICE_ZIP = List.of("docx", "xlsx");
    private static final List<String> OFFICE_OLE = List.of("doc", "xls");
    private static final List<String> PLAIN = List.of("csv", "txt");

    private final FileProperties properties;
    private final Set<String> allowed;

    public FileScanService(FileProperties properties) {
        this.properties = properties;
        this.allowed = new HashSet<>();
        if (StringUtils.hasText(properties.getAllowedExtensions())) {
            Arrays.stream(properties.getAllowedExtensions().split(","))
                    .map(String::trim)
                    .filter(StringUtils::hasText)
                    .map(value -> value.toLowerCase(Locale.ROOT))
                    .forEach(allowed::add);
        }
    }

    public void scan(String fileName, byte[] bytes) {
        String extension = extension(fileName);
        if (BLOCKED.contains(extension)) {
            throw BizException.badRequest("不允许上传该类型文件");
        }
        if (!allowed.contains(extension)) {
            throw BizException.badRequest("不支持的文件类型：" + (extension.isBlank() ? "无扩展名" : extension));
        }
        if (!matches(extension, bytes)) {
            throw BizException.badRequest("文件内容与扩展名不符");
        }
        if (StringUtils.hasText(properties.getClamavHost())) {
            scanWithClamAv(bytes);
        }
    }

    private boolean matches(String extension, byte[] bytes) {
        if (bytes.length == 0) {
            return false;
        }
        if (PLAIN.contains(extension)) {
            int limit = Math.min(bytes.length, 4096);
            for (int i = 0; i < limit; i++) {
                if (bytes[i] == 0) {
                    return false;
                }
            }
            return true;
        }
        if (IMAGE.contains(extension)) {
            return switch (extension) {
                case "png" -> startsWith(bytes, PNG);
                case "jpg", "jpeg" -> startsWith(bytes, JPEG);
                case "gif" -> startsWith(bytes, GIF);
                case "webp" -> startsWith(bytes, RIFF) && bytes.length > 12 && startsWith(bytes, 8, WEBP);
                default -> false;
            };
        }
        if ("pdf".equals(extension)) {
            return startsWith(bytes, PDF);
        }
        if (OFFICE_ZIP.contains(extension)) {
            return startsWith(bytes, ZIP);
        }
        if (OFFICE_OLE.contains(extension)) {
            return startsWith(bytes, OLE);
        }
        return false;
    }

    private void scanWithClamAv(byte[] bytes) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(properties.getClamavHost(), properties.getClamavPort()),
                    properties.getClamavTimeoutMillis());
            socket.setSoTimeout(properties.getClamavTimeoutMillis());
            OutputStream out = socket.getOutputStream();
            out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
            int offset = 0;
            while (offset < bytes.length) {
                int length = Math.min(8192, bytes.length - offset);
                out.write(ByteBuffer.allocate(4).putInt(length).array());
                out.write(bytes, offset, length);
                offset += length;
            }
            out.write(new byte[4]);
            out.flush();

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            String response = reader.readLine();
            if (response == null) {
                throw new BizException(ErrorCode.INTERNAL_ERROR, "病毒扫描服务返回异常");
            }
            if (response.contains("FOUND")) {
                throw BizException.badRequest("文件未通过病毒扫描");
            }
            if (!response.endsWith("OK")) {
                log.warn("unexpected ClamAV response: {}", response);
                throw new BizException(ErrorCode.INTERNAL_ERROR, "病毒扫描服务返回异常");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (IOException ex) {
            log.error("ClamAV unavailable at {}:{}", properties.getClamavHost(), properties.getClamavPort(), ex);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "病毒扫描服务不可用，请稍后再试");
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        return startsWith(data, 0, prefix);
    }

    private static boolean startsWith(byte[] data, int offset, byte[] prefix) {
        if (data.length < offset + prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[offset + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
