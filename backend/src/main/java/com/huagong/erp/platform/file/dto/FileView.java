package com.huagong.erp.platform.file.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

public record FileView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String originalName,
        Long size,
        String contentType,
        String sha256,
        String url
) {
}
