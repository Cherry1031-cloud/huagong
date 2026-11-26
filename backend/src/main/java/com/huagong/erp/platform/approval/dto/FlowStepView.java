package com.huagong.erp.platform.approval.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

public record FlowStepView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        Integer stepNo,
        String roleCode,
        String roleName
) {
}
