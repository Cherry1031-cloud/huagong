package com.huagong.erp.platform.crm.customer.dto;

import jakarta.validation.constraints.Size;

public record PoolActionRequest(@Size(max = 255) String reason) {
}
