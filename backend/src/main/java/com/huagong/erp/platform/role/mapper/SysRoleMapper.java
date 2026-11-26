package com.huagong.erp.platform.role.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.role.entity.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {

    @Select("""
            select r.*
            from sys_role r
            join sys_user_role ur on ur.role_id = r.id
            where ur.user_id = #{userId}
              and r.deleted_at is null
              and r.status = 1
            order by r.sort, r.id
            """)
    List<SysRole> selectByUserId(@Param("userId") Long userId);

    @Select("""
            select distinct rd.dept_id
            from sys_role_dept rd
            join sys_user_role ur on ur.role_id = rd.role_id
            where ur.user_id = #{userId}
            order by rd.dept_id
            """)
    List<Long> selectCustomDeptIdsByUserId(@Param("userId") Long userId);
}
