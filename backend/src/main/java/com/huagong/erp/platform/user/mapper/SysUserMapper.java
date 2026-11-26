package com.huagong.erp.platform.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.auth.security.DataScope;
import com.huagong.erp.platform.user.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    /**
     * Test/demo query for the data scope interceptor.
     */
    @Select("select * from sys_user where deleted_at is null order by id")
    @DataScope(deptColumn = "dept_id", ownerColumn = "id")
    List<SysUser> selectScopedList();
}
