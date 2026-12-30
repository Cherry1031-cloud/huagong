package com.huagong.erp.common.api;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * Minimal id/code/name dropdown projection (no phone/contact/remark fields).
 */
public record OptionItem(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name
) {
}
