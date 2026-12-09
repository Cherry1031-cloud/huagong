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
            select distinct p.permission
            from (
                select m.permission
                from sys_menu m
                join sys_role_menu rm on rm.menu_id = m.id
                join sys_user_role ur on ur.role_id = rm.role_id
                where ur.user_id = #{userId}
                  and m.deleted_at is null
                  and m.status = 1
                  and m.permission is not null
                  and m.permission <> ''
                union
                select up.permission
                from sys_user_permission up
                where up.user_id = #{userId} and up.effect = 'GRANT'
            ) p
            where p.permission not in (
                select up.permission from sys_user_permission up
                where up.user_id = #{userId} and up.effect = 'DENY'
            )
            order by p.permission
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
            left join sys_role_menu rm on rm.menu_id = m.id
            left join sys_user_role ur on ur.role_id = rm.role_id and ur.user_id = #{userId}
            where m.deleted_at is null
              and m.status = 1
              and (
                ur.user_id = #{userId}
                or (m.permission is not null and m.permission <> ''
                    and m.permission in (select up.permission from sys_user_permission up
                                          where up.user_id = #{userId} and up.effect = 'GRANT'))
              )
              and (m.permission is null or m.permission = ''
                   or m.permission not in (select up.permission from sys_user_permission up
                                            where up.user_id = #{userId} and up.effect = 'DENY'))
            order by m.sort, m.id
            """)
    List<SysMenu> selectByUserId(@Param("userId") Long userId);
}
