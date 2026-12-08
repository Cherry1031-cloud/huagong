package com.huagong.erp.platform.file.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public record AttachmentView(
        String id,
        String fileId,
        String name,
        long size,
        String contentType,
        String uploaderName,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createdAt,
        String url
) {
}
