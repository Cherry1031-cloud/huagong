package com.huagong.erp.platform.sales.delivery.dto;

import jakarta.validation.constraints.Size;

public record DeliveryReceiveRequest(
        @Size(max = 100) String receiver
) {
}
