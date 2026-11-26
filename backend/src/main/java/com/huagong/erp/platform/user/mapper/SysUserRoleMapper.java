package com.huagong.erp.platform.user.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysUserRoleMapper {

    @Select("select role_id from sys_user_role where user_id = #{userId} order by role_id")
    List<Long> selectRoleIds(@Param("userId") Long userId);

    @Select("<script>select user_id, role_id from sys_user_role where user_id in "
            + "<foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    List<UserRoleRow> selectByUserIds(@Param("userIds") List<Long> userIds);

    @Select("select count(*) from sys_user_role where role_id = #{roleId}")
    int countByRoleId(@Param("roleId") Long roleId);

    @Delete("delete from sys_user_role where user_id = #{userId}")
    int deleteByUserId(@Param("userId") Long userId);

    @Insert("insert into sys_user_role(tenant_id, user_id, role_id) values(1, #{userId}, #{roleId})")
    int insert(@Param("userId") Long userId, @Param("roleId") Long roleId);
}
