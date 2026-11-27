package com.huagong.erp.platform.auth.webauthn.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.auth.webauthn.entity.SysUserWebAuthn;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysUserWebAuthnMapper extends BaseMapper<SysUserWebAuthn> {

    @Delete("DELETE FROM sys_user_webauthn WHERE tenant_id = #{tenantId} AND id = #{id}")
    int hardDelete(@Param("tenantId") Long tenantId, @Param("id") Long id);
}
