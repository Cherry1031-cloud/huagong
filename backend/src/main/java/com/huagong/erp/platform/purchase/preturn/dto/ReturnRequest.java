package com.huagong.erp.platform.purchase.preturn.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record ReturnRequest(
        @NotNull(message = "供应商不能为空") Long supplierId,
        Long purchaseOrderId,
        @NotNull(message = "退货仓库不能为空") Long warehouseId,
        LocalDate returnDate,
        @Size(max = 500) String remark,
        @Valid @NotEmpty(message = "退货明细不能为空") List<ReturnItemRequest> items
) {
}
