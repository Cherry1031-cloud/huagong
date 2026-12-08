package com.huagong.erp.platform.crm.customer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CustomerRequest(
        @NotBlank(message = "客户名称不能为空") @Size(max = 200) String name,
        @Size(max = 100) String shortName,
        @Size(max = 20) String type,
        @Size(max = 50) String category,
        @Size(max = 20) String level,
        @Size(max = 20) String intentLevel,
        @Size(max = 50) String source,
        @Size(max = 50) String industry,
        @Size(max = 100) String region,
        @Size(max = 50) String phone,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        @Size(max = 64) String taxNo,
        @Size(max = 255) String address,
        Long companyId,
        BigDecimal creditLimit,
        Integer status,
        @Size(max = 500) String remark
) {
}
