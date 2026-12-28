package com.huagong.erp.platform.user.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.auth.security.DataScope;
import com.huagong.erp.platform.user.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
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

    /**
     * Usernames are unique per tenant; mobile clients sign in with only a
     * username and password, so the tenant is resolved from the account.
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("select u.* from sys_user u join sys_tenant t on t.id = u.tenant_id "
            + "where u.username = #{username} and u.deleted_at is null and t.deleted_at is null "
            + "order by u.id")
    List<SysUser> selectByUsernameAcrossTenants(@Param("username") String username);
}
