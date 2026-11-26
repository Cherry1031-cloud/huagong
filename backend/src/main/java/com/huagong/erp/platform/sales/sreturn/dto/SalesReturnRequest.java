package com.huagong.erp.platform.sales.sreturn.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record SalesReturnRequest(
        @NotNull(message = "客户不能为空") Long customerId,
        Long contractId,
        @NotNull(message = "退货仓库不能为空") Long warehouseId,
        LocalDate returnDate,
        @Size(max = 255) String reason,
        @Size(max = 500) String remark,
        @Valid @NotEmpty(message = "退货明细不能为空") List<SalesReturnItemRequest> items
) {
}
