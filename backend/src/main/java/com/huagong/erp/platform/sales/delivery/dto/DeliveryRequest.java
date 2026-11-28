package com.huagong.erp.platform.sales.delivery.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record DeliveryRequest(
        @NotNull(message = "合同不能为空") Long contractId,
        @NotNull(message = "仓库不能为空") Long warehouseId,
        LocalDate deliveryDate,
        @Size(max = 100) String logisticsCompany,
        @Size(max = 100) String trackingNo,
        @Size(max = 500) String remark,
        @Valid @NotEmpty(message = "出库明细不能为空") List<DeliveryItemRequest> items
) {
}
