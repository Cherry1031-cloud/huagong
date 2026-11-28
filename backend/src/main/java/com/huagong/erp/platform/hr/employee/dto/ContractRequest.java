package com.huagong.erp.platform.hr.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ContractRequest(
        @NotBlank(message = "合同编号不能为空") @Size(max = 50) String contractNo,
        @Size(max = 20) String contractType,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 20) String status,
        @Size(max = 500) String remark
) {
}
