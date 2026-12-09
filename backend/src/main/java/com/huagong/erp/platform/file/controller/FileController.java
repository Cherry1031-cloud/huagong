package com.huagong.erp.platform.file.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.file.dto.AttachmentView;
import com.huagong.erp.platform.file.dto.FileView;
import com.huagong.erp.platform.file.service.FileService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuditLog(module = "file", action = "upload")
    @RequiresPermission("system:file:upload")
    public Result<FileView> upload(@RequestPart("file") MultipartFile file) {
        return Result.success(fileService.upload(file));
    }

    @PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuditLog(module = "file", action = "upload-attachment")
    public Result<AttachmentView> uploadAttachment(@RequestPart("file") MultipartFile file,
                                                   @RequestParam String bizType,
                                                   @RequestParam Long bizId) {
        return Result.success(fileService.uploadAttachment(file, bizType, bizId));
    }

    @GetMapping("/attachments")
    public Result<java.util.List<AttachmentView>> attachments(@RequestParam String bizType,
                                                              @RequestParam Long bizId) {
        return Result.success(fileService.attachments(bizType, bizId));
    }

    @DeleteMapping("/attachments/{id}")
    @AuditLog(module = "file", action = "delete-attachment")
    public Result<Void> deleteAttachment(@PathVariable Long id) {
        fileService.deleteAttachment(id);
        return Result.success();
    }

    @GetMapping("/{id}")
    @AuditLog(module = "file", action = "download")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        FileService.FileDownload download = fileService.download(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.metadata().getOriginalName(), StandardCharsets.UTF_8)
                .build();
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(download.metadata().getContentType());
        } catch (IllegalArgumentException ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox")
                .contentType(mediaType)
                .contentLength(download.metadata().getSize())
                .body(download.resource());
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        fileService.delete(id);
        return Result.success();
    }
}
