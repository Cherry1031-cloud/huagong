package com.huagong.erp.platform.file.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.file.config.FileProperties;
import com.huagong.erp.platform.file.dto.FileView;
import com.huagong.erp.platform.file.entity.SysFile;
import com.huagong.erp.platform.file.mapper.SysFileMapper;
import com.huagong.erp.platform.file.storage.FileStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    private static final Pattern EXTENSION = Pattern.compile("[A-Za-z0-9]{1,10}");

    private final SysFileMapper fileMapper;
    private final FileStorage fileStorage;
    private final FileProperties properties;
    private final FileScanService fileScanService;

    @Transactional
    public FileView upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("文件不能为空");
        }
        if (file.getSize() > properties.getMaxSize()) {
            throw BizException.badRequest("文件超过大小限制");
        }

        String originalName = safeName(file.getOriginalFilename());
        String objectKey = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"))
                + "/" + UUID.randomUUID().toString().replace("-", "") + extension(originalName);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "读取文件失败");
        }
        fileScanService.scan(originalName, bytes);

        try {
            fileStorage.store(objectKey, new ByteArrayInputStream(bytes));
        } catch (IOException ex) {
            log.error("failed to store file {}", objectKey, ex);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "保存文件失败");
        }

        SysFile entity = new SysFile();
        entity.setBucket("local");
        entity.setObjectKey(objectKey);
        entity.setOriginalName(originalName);
        entity.setSize(file.getSize());
        entity.setContentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        entity.setSha256(sha256(bytes));
        LoginUser current = CurrentUser.get();
        entity.setUploaderId(current == null ? null : current.id());
        fileMapper.insert(entity);

        return new FileView(entity.getId(), entity.getOriginalName(), entity.getSize(),
                entity.getContentType(), entity.getSha256(), "/api/v1/files/" + entity.getId());
    }

    public FileDownload download(Long id) {
        SysFile entity = requireFile(id);
        Resource resource = fileStorage.load(entity.getObjectKey());
        if (!resource.exists()) {
            throw BizException.notFound("文件已丢失");
        }
        return new FileDownload(entity, resource);
    }

    @Transactional
    public void delete(Long id) {
        SysFile entity = requireFile(id);
        LoginUser current = CurrentUser.require();
        if (!current.id().equals(entity.getUploaderId()) && !current.roles().contains("R_SUPER")) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权删除该文件");
        }
        fileMapper.deleteById(id);
        try {
            fileStorage.delete(entity.getObjectKey());
        } catch (IOException ex) {
            log.warn("failed to delete physical file {}", entity.getObjectKey(), ex);
        }
    }

    private SysFile requireFile(Long id) {
        SysFile entity = fileMapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound("文件不存在");
        }
        return entity;
    }

    private static String safeName(String name) {
        if (name == null || name.isBlank()) {
            return "file";
        }
        String base = Paths.get(name).getFileName().toString();
        return base.length() > 255 ? base.substring(0, 255) : base;
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return EXTENSION.matcher(ext).matches() ? "." + ext : "";
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    public record FileDownload(SysFile metadata, Resource resource) {
    }
}
