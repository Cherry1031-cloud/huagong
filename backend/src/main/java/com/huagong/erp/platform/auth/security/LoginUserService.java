package com.huagong.erp.platform.auth.security;

import com.huagong.erp.platform.role.entity.SysRole;
import com.huagong.erp.platform.role.mapper.SysRoleMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LoginUserService {

    private final SysRoleMapper roleMapper;

    public LoginUser build(SysUser user) {
        List<SysRole> roles = roleMapper.selectByUserId(user.getId());
        List<String> roleCodes = roles.stream().map(SysRole::getCode).toList();
        DataScopeType dataScope = DataScopeType.resolve(roles.stream().map(SysRole::getDataScope).toList());
        List<Long> customDeptIds = dataScope == DataScopeType.CUSTOM
                ? roleMapper.selectCustomDeptIdsByUserId(user.getId())
                : List.of();
        return new LoginUser(user.getId(), user.getUsername(), roleCodes, user.getDeptId(),
                dataScope, customDeptIds, user.getTenantId());
    }
}
