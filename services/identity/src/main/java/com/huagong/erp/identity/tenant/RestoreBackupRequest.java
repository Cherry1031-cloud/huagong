package com.huagong.erp.identity.tenant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RestoreBackupRequest(
        @NotBlank(message = "备份 Schema 不能为空")
        @Size(max = 64, message = "备份 Schema 名称过长")
        String backup
) {
}
