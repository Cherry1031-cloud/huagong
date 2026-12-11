package com.huagong.erp.platform.openapi.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.openapi.entity.SysApiKey;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.openapi.entity.SysApiKey;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysApiKeyMapper extends BaseMapper<SysApiKey> {

    /** API keys are globally unique and looked up before a tenant is known. */
    @InterceptorIgnore(tenantLine = "true")
    @Select("select * from sys_api_key where access_key = #{accessKey} and deleted_at is null limit 1")
    SysApiKey selectByAccessKeyAcrossTenants(@Param("accessKey") String accessKey);
}
