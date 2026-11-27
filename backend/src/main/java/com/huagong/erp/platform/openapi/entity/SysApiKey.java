package com.huagong.erp.platform.openapi.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_api_key")
public class SysApiKey extends BaseEntity {

    private String name;

    private String accessKey;

    private String secretHash;

    private String scopes;

    private Integer status;

    private LocalDateTime lastUsedAt;

    private Long requestCount;

    private String remark;
}
