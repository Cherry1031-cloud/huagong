package com.huagong.erp.platform.role.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysRoleDeptMapper {

    @Select("select dept_id from sys_role_dept where role_id = #{roleId} order by dept_id")
    List<Long> selectDeptIds(@Param("roleId") Long roleId);

    @Delete("delete from sys_role_dept where role_id = #{roleId}")
    int deleteByRoleId(@Param("roleId") Long roleId);

    @Insert("insert into sys_role_dept(tenant_id, role_id, dept_id) values(1, #{roleId}, #{deptId})")
    int insert(@Param("roleId") Long roleId, @Param("deptId") Long deptId);
}
