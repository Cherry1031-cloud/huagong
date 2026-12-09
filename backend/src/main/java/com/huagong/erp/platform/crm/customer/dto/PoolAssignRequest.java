package com.huagong.erp.platform.crm.customer.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PoolAssignRequest(
        @NotNull(message = "接收人不能为空") Long ownerId,
        @Size(max = 255) String reason
) {
}
