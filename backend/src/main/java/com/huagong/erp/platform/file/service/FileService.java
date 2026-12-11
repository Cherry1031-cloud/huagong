package com.huagong.erp.platform.file.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.PermissionChecker;
import com.huagong.erp.platform.file.config.FileProperties;
import com.huagong.erp.platform.file.dto.FileView;
import com.huagong.erp.platform.file.entity.SysFile;
import com.huagong.erp.platform.file.dto.AttachmentView;
import com.huagong.erp.platform.file.entity.SysAttachment;
import com.huagong.erp.platform.file.mapper.SysAttachmentMapper;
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
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    private static final Pattern EXTENSION = Pattern.compile("[A-Za-z0-9]{1,10}");
    private static final Set<String> BIZ_TYPES = Set.of(
            "CUSTOMER", "SUPPLIER", "PRODUCT", "CONTRACT", "QUOTATION",
            "PURCHASE_ORDER", "SALES_RETURN", "PURCHASE_RETURN", "INVOICE",
            "EXPENSE", "QUALITY", "AFTER_SALE", "EMPLOYEE", "APPROVAL", "PAYMENT", "OTHER");

    /** Permission prefix guarding each attachment business type. */
    private static final java.util.Map<String, String> BIZ_PERMISSIONS = java.util.Map.ofEntries(
            java.util.Map.entry("CUSTOMER", "crm:customer"),
            java.util.Map.entry("SUPPLIER", "pur:supplier"),
            java.util.Map.entry("PRODUCT", "inv:product"),
            java.util.Map.entry("CONTRACT", "sal:contract"),
            java.util.Map.entry("QUOTATION", "sal:quotation"),
            java.util.Map.entry("PURCHASE_ORDER", "pur:order"),
            java.util.Map.entry("SALES_RETURN", "sal:return"),
            java.util.Map.entry("PURCHASE_RETURN", "pur:return"),
            java.util.Map.entry("INVOICE", "fin:invoice"),
            java.util.Map.entry("EXPENSE", "fin:expense"),
            java.util.Map.entry("AFTER_SALE", "sal:aftersale"),
            java.util.Map.entry("EMPLOYEE", "hr:employee"),
            java.util.Map.entry("QUALITY", "qc:inspection"),
            java.util.Map.entry("PAYMENT", "fin:payable"),
            java.util.Map.entry("APPROVAL", "approval"));

    /**
     * Business types that are not tied to one permission prefix are only
     * visible to their uploader (or a super administrator).
     */
    private static final Set<String> UPLOADER_ONLY_TYPES = Set.of("OTHER");

    private final SysFileMapper fileMapper;
    private final SysAttachmentMapper attachmentMapper;
    private final FileStorage fileStorage;
    private final FileProperties properties;
    private final FileScanService fileScanService;
    private final com.huagong.erp.platform.auth.security.BizRecordGuard bizRecordGuard;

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

    @Transactional
    public AttachmentView uploadAttachment(MultipartFile file, String bizType, Long bizId) {
        String type = normalizeBizType(bizType);
        if (bizId == null) {
            throw BizException.badRequest("业务单据不能为空");
        }
        assertBizPermission(type, "write");
        bizRecordGuard.assertAccess(type, bizId);
        FileView uploaded = upload(file);
        SysAttachment attachment = new SysAttachment();
        attachment.setBizType(type);
        attachment.setBizId(bizId);
        attachment.setFileId(Long.valueOf(uploaded.id()));
        LoginUser current = CurrentUser.get();
        attachment.setCreatedBy(current == null ? null : current.id());
        attachmentMapper.insert(attachment);
        return toAttachmentView(attachment, fileMapper.selectById(Long.valueOf(uploaded.id())));
    }

    public List<AttachmentView> attachments(String bizType, Long bizId) {
        String type = normalizeBizType(bizType);
        if (bizId == null) {
            throw BizException.badRequest("业务单据不能为空");
        }
        assertBizPermission(type, "query");
        bizRecordGuard.assertAccess(type, bizId);
        List<SysAttachment> links = attachmentMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysAttachment>lambdaQuery()
                        .eq(SysAttachment::getBizType, type)
                        .eq(SysAttachment::getBizId, bizId)
                        .orderByDesc(SysAttachment::getId));
        if (UPLOADER_ONLY_TYPES.contains(type)) {
            LoginUser current = CurrentUser.require();
            boolean superUser = current.roles() != null && current.roles().contains("R_SUPER");
            if (!superUser) {
                links = links.stream()
                        .filter(link -> current.id().equals(link.getCreatedBy()))
                        .toList();
            }
        }
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> fileIds = links.stream().map(SysAttachment::getFileId)
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        var files = fileIds.isEmpty() ? List.<SysFile>of() : fileMapper.selectBatchIds(fileIds);
        var byId = files.stream().collect(java.util.stream.Collectors.toMap(SysFile::getId, f -> f));
        return links.stream().map(link -> toAttachmentView(link, byId.get(link.getFileId())))
                .filter(java.util.Objects::nonNull).toList();
    }

    @Transactional
    public void deleteAttachment(Long id) {
        SysAttachment attachment = attachmentMapper.selectById(id);
        if (attachment == null) {
            throw BizException.notFound("附件不存在");
        }
        LoginUser current = CurrentUser.require();
        boolean own = current.id().equals(attachment.getCreatedBy());
        boolean superUser = current.roles() != null && current.roles().contains("R_SUPER");
        if (!own && !superUser
                && (!canAccess(attachment.getBizType(), "delete")
                || !bizRecordGuard.canAccess(attachment.getBizType(), attachment.getBizId()))) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权删除该附件");
        }
        attachmentMapper.deleteById(id);
    }

    private boolean canAccess(String bizType, String action) {
        String prefix = BIZ_PERMISSIONS.get(bizType);
        if (prefix == null) {
            // Unknown / uploader-only types must never be readable by everyone.
            return false;
        }
        return switch (action) {
            case "write" -> PermissionChecker.hasAny(prefix + ":create", prefix + ":update");
            case "delete" -> PermissionChecker.hasAny(prefix + ":delete", prefix + ":update");
            default -> PermissionChecker.has(prefix + ":query");
        };
    }

    private void assertBizPermission(String bizType, String action) {
        if (UPLOADER_ONLY_TYPES.contains(bizType)) {
            // Uploader-only types are guarded by ownership checks, not a role code.
            return;
        }
        if (!canAccess(bizType, action)) {
            throw new BizException(ErrorCode.FORBIDDEN,
                    "无权" + ("write".equals(action) ? "上传" : "访问") + "该业务附件");
        }
    }

    private static String normalizeBizType(String bizType) {
        String type = bizType == null ? "" : bizType.trim().toUpperCase(Locale.ROOT);
        if (!BIZ_TYPES.contains(type)) {
            throw BizException.badRequest("不支持的附件业务类型：" + bizType);
        }
        return type;
    }

    private AttachmentView toAttachmentView(SysAttachment attachment, SysFile file) {
        if (file == null) {
            return null;
        }
        return new AttachmentView(String.valueOf(attachment.getId()), String.valueOf(file.getId()),
                file.getOriginalName(), file.getSize() == null ? 0 : file.getSize(),
                file.getContentType(), null, attachment.getCreatedAt(),
                "/api/v1/files/" + file.getId());
    }

    public FileDownload download(Long id) {
        SysFile entity = requireFile(id);
        List<SysAttachment> links = attachmentMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysAttachment>lambdaQuery()
                        .eq(SysAttachment::getFileId, id));
        LoginUser current = CurrentUser.require();
        boolean uploader = current.id().equals(entity.getUploaderId());
        boolean superUser = current.roles() != null && current.roles().contains("R_SUPER");
        if (!links.isEmpty()) {
            // A linked file is only downloadable through an accessible owning
            // record; the generic file permission must not bypass data scope.
            boolean allowed = links.stream().anyMatch(link ->
                    canAccess(link.getBizType(), "query")
                            && bizRecordGuard.canAccess(link.getBizType(), link.getBizId()));
            if (!allowed) {
                throw new BizException(ErrorCode.FORBIDDEN, "无权下载该业务附件");
            }
        } else if (!uploader && !superUser
                && !PermissionChecker.has("system:file:download")) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权下载该文件");
        }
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
