package com.huagong.erp.platform.finance.opening.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.finance.opening.entity.FinOpeningBalance;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface FinOpeningBalanceMapper extends BaseMapper<FinOpeningBalance> {

    @Delete("DELETE FROM fin_opening_balance WHERE fiscal_year = #{year}"
            + " AND (company_id = #{companyId} OR company_id IS NULL)")
    int hardDeleteByYear(@Param("year") Integer year,
                         @Param("companyId") Long companyId);
}
