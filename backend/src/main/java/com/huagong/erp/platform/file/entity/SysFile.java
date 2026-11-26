package com.huagong.erp.platform.file.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_file")
public class SysFile extends BaseEntity {

    private String bucket;

    private String objectKey;

    private String originalName;

    private Long size;

    private String contentType;

    private String sha256;

    private Long uploaderId;
}
