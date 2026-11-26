package com.huagong.erp.platform.number.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("sys_number_rule")
public class SysNumberRule extends BaseEntity {

    private String code;

    private String name;

    private String prefix;

    private String datePattern;

    private Integer seqLength;

    private String resetCycle;

    private Long currentSeq;

    private String currentPeriod;

    private Integer status;
}
