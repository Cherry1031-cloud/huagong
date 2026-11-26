package com.huagong.erp.platform.role.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record IdsRequest(@NotNull(message = "ids 不能为空") List<Long> ids) {
}
