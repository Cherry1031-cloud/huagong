package com.huagong.erp.platform.number.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record NumberRuleRequest(
        @NotBlank(message = "规则编码不能为空") @Size(max = 64) String code,
        @NotBlank(message = "规则名称不能为空") @Size(max = 100) String name,
        @Size(max = 20) String prefix,
        @Size(max = 20) String datePattern,
        @Min(value = 1, message = "流水号位数至少为 1")
        @Max(value = 12, message = "流水号位数最多为 12")
        Integer seqLength,
        @NotBlank(message = "重置周期不能为空")
        @Pattern(regexp = "DAILY|MONTHLY|YEARLY|NEVER", message = "重置周期不合法")
        String resetCycle,
        Integer status
) {
}
