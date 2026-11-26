package com.huagong.erp.platform.dict.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DictItemRequest(
        @NotBlank(message = "字典类型不能为空") @Size(max = 64) String type,
        @NotBlank(message = "字典标签不能为空") @Size(max = 100) String label,
        @NotBlank(message = "字典值不能为空") @Size(max = 100) String value,
        Integer sort,
        @Size(max = 32) String color,
        Integer status,
        @Size(max = 255) String remark
) {
}
