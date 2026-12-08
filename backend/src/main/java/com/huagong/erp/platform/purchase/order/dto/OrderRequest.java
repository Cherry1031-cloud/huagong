package com.huagong.erp.platform.purchase.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record OrderRequest(
        @NotNull(message = "供应商不能为空") Long supplierId,
        LocalDate orderDate,
        LocalDate expectedDate,
        @Size(max = 500) String remark,
        Long companyId,
        @Valid @NotEmpty(message = "采购明细不能为空") List<OrderItemRequest> items
) {
}
