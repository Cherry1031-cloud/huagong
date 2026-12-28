package com.huagong.erp.platform.appversion.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

/**
 * A published Android APK stored on the server for in-app self-update.
 */
@Getter
@Setter
@TableName("sys_app_release")
public class SysAppRelease extends BaseEntity {

    private String platform;

    private Integer versionCode;

    private String versionName;

    private String fileName;

    private String objectKey;

    private Long fileSize;

    private String md5;

    private String notes;

    private Integer forceUpdate;

    private Integer published;

    private Integer downloadCount;

    private String createdBy;
}
