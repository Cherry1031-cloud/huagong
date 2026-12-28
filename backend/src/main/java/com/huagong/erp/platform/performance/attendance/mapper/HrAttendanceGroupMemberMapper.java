package com.huagong.erp.platform.performance.attendance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroupMember;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface HrAttendanceGroupMemberMapper extends BaseMapper<HrAttendanceGroupMember> {

    /** Physical delete so the unique (tenant_id, user_id) key can be reused when re-assigning members. */
    @Delete("DELETE FROM hr_attendance_group_member WHERE group_id = #{groupId}")
    int deleteByGroupId(@Param("groupId") Long groupId);

    @Delete("DELETE FROM hr_attendance_group_member WHERE user_id = #{userId}")
    int deleteByUserId(@Param("userId") Long userId);
}
