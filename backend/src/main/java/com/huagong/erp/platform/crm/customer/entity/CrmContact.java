package com.huagong.erp.platform.crm.customer.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("crm_contact")
public class CrmContact extends BaseEntity {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long customerId;

    private String name;

    private String gender;

    private String title;

    private String phone;

    private String mobile;

    private String email;

    private String wechat;

    private Integer isPrimary;

    private String remark;
}
