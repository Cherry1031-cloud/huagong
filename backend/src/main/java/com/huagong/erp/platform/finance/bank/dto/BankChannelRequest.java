package com.huagong.erp.platform.finance.bank.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BankChannelRequest(
        @NotBlank(message = "名称不能为空") @Size(max = 100) String name,
        @NotNull(message = "银行账户不能为空") Long bankAccountId,
        @Size(max = 50) String provider,
        @NotBlank(message = "接口地址不能为空") @Size(max = 500) String apiUrl,
        @Size(max = 100) String appKey,
        @Size(max = 200) String appSecret,
        Integer enabled,
        @Size(max = 500) String remark
) {
}
