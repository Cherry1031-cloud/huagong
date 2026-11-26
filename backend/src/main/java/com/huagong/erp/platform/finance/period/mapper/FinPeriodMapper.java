package com.huagong.erp.platform.finance.period.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.finance.period.entity.FinPeriod;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface FinPeriodMapper extends BaseMapper<FinPeriod> {

    @Delete("delete from fin_period where tenant_id = 1 and period = #{period}")
    int hardDeleteByPeriod(@Param("period") String period);
}
