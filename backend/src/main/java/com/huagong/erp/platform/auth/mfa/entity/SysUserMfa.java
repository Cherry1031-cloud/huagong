package com.huagong.erp.platform.auth.mfa.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_user_mfa")
public class SysUserMfa extends BaseEntity {

    private Long userId;

    /** Base32 TOTP secret, AES-GCM encrypted at rest. */
    private String secret;

    private Integer enabled;

    /** Comma-separated SHA-256 hashes of unused recovery codes. */
    private String recoveryCodes;

    private LocalDateTime confirmedAt;
}
