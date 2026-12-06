package com.huagong.erp.crm.lead;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record LeadRequest(
        @NotBlank(message = "线索名称不能为空") @Size(max = 200) String name,
        @Size(max = 100) String contact,
        @Size(max = 32) String phone,
        @Size(max = 128) String email,
        @Size(max = 50) String source,
        @Size(max = 20) String status,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime nextFollowTime,
        @Size(max = 500) String remark
) {
}
