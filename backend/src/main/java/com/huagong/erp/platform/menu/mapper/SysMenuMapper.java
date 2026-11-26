package com.huagong.erp.platform.menu.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.menu.entity.SysMenu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenu> {

    @Select("""
            select distinct m.permission
            from sys_menu m
            join sys_role_menu rm on rm.menu_id = m.id
            join sys_user_role ur on ur.role_id = rm.role_id
            where ur.user_id = #{userId}
              and m.deleted_at is null
              and m.status = 1
              and m.permission is not null
              and m.permission <> ''
            order by m.permission
            """)
    List<String> selectPermissionsByUserId(@Param("userId") Long userId);

    @Select("""
            select *
            from sys_menu
            where deleted_at is null and status = 1
            order by sort, id
            """)
    List<SysMenu> selectAllEnabled();

    @Select("""
            select distinct m.*
            from sys_menu m
            join sys_role_menu rm on rm.menu_id = m.id
            join sys_user_role ur on ur.role_id = rm.role_id
            where ur.user_id = #{userId}
              and m.deleted_at is null
              and m.status = 1
            order by m.sort, m.id
            """)
    List<SysMenu> selectByUserId(@Param("userId") Long userId);
}
