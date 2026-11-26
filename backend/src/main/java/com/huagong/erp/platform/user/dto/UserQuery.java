package com.huagong.erp.platform.user.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserQuery extends PageParam {

    private Integer status;

    private Long deptId;
}
