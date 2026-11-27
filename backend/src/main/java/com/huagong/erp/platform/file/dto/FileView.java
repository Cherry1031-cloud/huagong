package com.huagong.erp.platform.file.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

public record FileView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String originalName,
        Long size,
        String contentType,
        String sha256,
        String url
) {
}
