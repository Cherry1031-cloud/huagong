package com.huagong.erp.platform.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.LoginUserService;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class DataScopeInterceptorTest {

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private LoginUserService loginUserService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousContextSeesNothing() {
        assertThat(userMapper.selectScopedList()).isEmpty();
    }

    @Test
    void adminWithAllScopeSeesEverything() {
        authenticate("admin");

        assertThat(userMapper.selectScopedList()).hasSize(3);
    }

    @Test
    void departmentManagerSeesOwnDepartmentAndChildren() {
        authenticate("sales_mgr");

        assertThat(userMapper.selectScopedList())
                .extracting(SysUser::getUsername)
                .containsExactlyInAnyOrder("sales_mgr", "sales01");
    }

    @Test
    void salesRepSeesOnlySelf() {
        authenticate("sales01");

        assertThat(userMapper.selectScopedList())
                .extracting(SysUser::getId)
                .containsExactly(1002L);
    }

    private void authenticate(String username) {
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username));
        LoginUser loginUser = loginUserService.build(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
    }
}
