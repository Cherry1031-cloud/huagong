package com.huagong.erp.platform.performance.payroll.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.performance.payroll.entity.HrPayroll;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface HrPayrollMapper extends BaseMapper<HrPayroll> {

    @Delete("delete from hr_payroll where tenant_id = 1 and user_id = #{userId} and period = #{period}")
    int hardDeleteByUserAndPeriod(@Param("userId") Long userId, @Param("period") String period);
}
