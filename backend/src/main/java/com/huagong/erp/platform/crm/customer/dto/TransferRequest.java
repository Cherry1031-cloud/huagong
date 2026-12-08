package com.huagong.erp.platform.crm.customer.dto;

import jakarta.validation.constraints.NotNull;

public record TransferRequest(@NotNull(message = "接收人不能为空") Long ownerId) {
}
