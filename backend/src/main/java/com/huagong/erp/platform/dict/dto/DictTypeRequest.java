package com.huagong.erp.platform.dict.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DictTypeRequest(
        @NotBlank(message = "字典类型不能为空") @Size(max = 64) String type,
        @NotBlank(message = "字典名称不能为空") @Size(max = 64) String name,
        Integer status,
        @Size(max = 255) String remark
) {
}
