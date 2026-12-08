package com.huagong.erp.platform.file.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_attachment")
public class SysAttachment extends BaseEntity {

    private String bizType;

    private Long bizId;

    private Long fileId;

    private Long createdBy;
}
