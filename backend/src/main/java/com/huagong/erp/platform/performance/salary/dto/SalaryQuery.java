package com.huagong.erp.platform.performance.salary.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SalaryQuery extends PageParam {

    private Integer status;
}
