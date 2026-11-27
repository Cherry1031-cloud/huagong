package com.huagong.erp.platform.auth.webauthn.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_user_webauthn")
public class SysUserWebAuthn extends BaseEntity {

    private Long userId;

    /** Base64URL credential id. */
    private String credentialId;

    private String name;

    /** Raw registration response JSON, re-parsed when authenticating. */
    private String registrationJson;

    private Long signCount;

    private String transports;

    private LocalDateTime lastUsedAt;
}
