package com.huagong.erp.platform.performance.salary.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.performance.salary.entity.HrSalaryConfig;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface HrSalaryConfigMapper extends BaseMapper<HrSalaryConfig> {

    @Delete("delete from hr_salary_config where id = #{id}")
    int hardDeleteById(@Param("id") Long id);

    @Delete("delete from hr_salary_config where tenant_id = 1 and user_id = #{userId}")
    int hardDeleteByUserId(@Param("userId") Long userId);
}
