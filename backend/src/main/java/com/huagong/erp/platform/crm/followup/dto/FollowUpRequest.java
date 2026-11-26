package com.huagong.erp.platform.crm.followup.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record FollowUpRequest(
        @NotNull(message = "客户不能为空") Long customerId,
        Long contactId,
        @Size(max = 20) String type,
        @NotBlank(message = "跟进内容不能为空") @Size(max = 2000) String content,
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime nextTime
) {
}
