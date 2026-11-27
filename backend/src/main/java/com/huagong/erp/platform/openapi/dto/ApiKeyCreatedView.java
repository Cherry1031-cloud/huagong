package com.huagong.erp.platform.openapi.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

public record ApiKeyCreatedView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String accessKey,
        String secret
) {
}
