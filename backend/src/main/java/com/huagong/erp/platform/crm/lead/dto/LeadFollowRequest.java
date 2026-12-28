package com.huagong.erp.platform.crm.lead.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record LeadFollowRequest(
        @NotBlank(message = "跟进内容不能为空") @Size(max = 2000) String content,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime nextFollowTime
) {
}
