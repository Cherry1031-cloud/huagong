package com.huagong.erp.platform.finance.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountRequest(
        @NotBlank(message = "科目编码不能为空") @Size(max = 20) String code,
        @NotBlank(message = "科目名称不能为空") @Size(max = 100) String name,
        @NotBlank(message = "科目类别不能为空") String category,
        @NotBlank(message = "余额方向不能为空") String direction,
        Long parentId,
        Integer status,
        @Size(max = 500) String remark
) {
}
