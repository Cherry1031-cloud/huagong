package com.huagong.erp.platform.sales.delivery.dto;

import jakarta.validation.constraints.Size;

public record DeliveryShipRequest(
        @Size(max = 100) String logisticsCompany,
        @Size(max = 100) String trackingNo
) {
}
