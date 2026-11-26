package com.huagong.erp.platform.number.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.number.entity.SysNumberRule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SysNumberRuleMapper extends BaseMapper<SysNumberRule> {

    @Select("select * from sys_number_rule where code = #{code} and deleted_at is null for update")
    SysNumberRule selectByCodeForUpdate(@Param("code") String code);
}
