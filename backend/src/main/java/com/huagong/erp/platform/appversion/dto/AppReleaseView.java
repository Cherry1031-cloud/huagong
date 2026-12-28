package com.huagong.erp.platform.appversion.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record AppReleaseView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String platform,
        int versionCode,
        String versionName,
        String fileName,
        long fileSize,
        String md5,
        String notes,
        boolean force,
        boolean published,
        int downloadCount,
        String createdBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String downloadUrl
) {
}
