package com.huagong.erp.platform.performance.commission.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.performance.commission.entity.FinCommission;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface FinCommissionMapper extends BaseMapper<FinCommission> {

    @Delete("delete from fin_commission where tenant_id = 1 and user_id = #{userId} and period = #{period}")
    int hardDeleteByUserAndPeriod(@Param("userId") Long userId, @Param("period") String period);
}
