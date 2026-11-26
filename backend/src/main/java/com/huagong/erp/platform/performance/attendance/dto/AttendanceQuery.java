package com.huagong.erp.platform.performance.attendance.dto;

import com.huagong.erp.common.api.PageParam;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AttendanceQuery extends PageParam {

    private String period;

    private Long userId;
}
