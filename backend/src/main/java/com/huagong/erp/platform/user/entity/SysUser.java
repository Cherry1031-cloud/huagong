package com.huagong.erp.platform.user.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("sys_user")
public class SysUser extends BaseEntity {

    private String username;

    @JsonIgnore
    private String passwordHash;

    private Integer mustChangePassword;

    private String realName;

    private String nickname;

    private String phone;

    private String email;

    private String avatar;

    private Long deptId;

    private Long postId;

    private Integer status;

    private LocalDateTime lastLoginAt;

    private String lastLoginIp;
}
