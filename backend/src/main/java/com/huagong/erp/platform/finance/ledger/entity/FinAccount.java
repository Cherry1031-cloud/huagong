package com.huagong.erp.platform.finance.ledger.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("fin_account")
public class FinAccount extends BaseEntity {

    private String code;

    private String name;

    private String category;

    private String direction;

    private Long parentId;

    private Integer level;

    private Integer status;

    private String remark;
}
