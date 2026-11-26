package com.huagong.erp.platform.role.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RoleQuery extends PageParam {

    private Integer status;
}
