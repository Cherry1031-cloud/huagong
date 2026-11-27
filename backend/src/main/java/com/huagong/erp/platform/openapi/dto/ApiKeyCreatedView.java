package com.huagong.erp.platform.openapi.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

public record ApiKeyCreatedView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String accessKey,
        String secret
) {
}
