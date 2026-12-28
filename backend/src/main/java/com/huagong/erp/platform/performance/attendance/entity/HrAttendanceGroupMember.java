package com.huagong.erp.platform.performance.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.huagong.erp.common.mybatis.BaseEntity;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("hr_attendance_group_member")
public class HrAttendanceGroupMember extends BaseEntity {

    private Long groupId;

    private Long userId;
}
