package com.huagong.erp.platform.user.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import com.huagong.erp.platform.user.dto.UserPermissionRequest;
import com.huagong.erp.platform.user.dto.UserPermissionView;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * User-level grants/denies layered over role menus.
 */
@Service
@RequiredArgsConstructor
public class UserPermissionService {

    private final JdbcTemplate jdbc;
    private final SysUserMapper userMapper;
    private final SysMenuMapper menuMapper;

    public UserPermissionView view(Long userId) {
        requireUser(userId);
        List<String> grants = jdbc.queryForList("""
                SELECT permission FROM sys_user_permission
                 WHERE tenant_id = ? AND user_id = ? AND effect = 'GRANT'
                 ORDER BY permission
                """, String.class, tenant(), userId);
        List<String> denies = jdbc.queryForList("""
                SELECT permission FROM sys_user_permission
                 WHERE tenant_id = ? AND user_id = ? AND effect = 'DENY'
                 ORDER BY permission
                """, String.class, tenant(), userId);
        return new UserPermissionView(menuMapper.selectPermissionsByUserId(userId), grants, denies);
    }

    public List<String> catalog() {
        return jdbc.queryForList("""
                SELECT DISTINCT permission FROM sys_menu
                 WHERE deleted_at IS NULL AND status = 1
                   AND permission IS NOT NULL AND permission <> ''
                 ORDER BY permission
                """, String.class);
    }

    @Transactional
    public void update(Long userId, UserPermissionRequest request) {
        requireUser(userId);
        Set<String> catalog = new LinkedHashSet<>(catalog());
        Set<String> grants = clean(request.grants());
        Set<String> denies = clean(request.denies());
        for (String code : grants) {
            if (!catalog.contains(code)) {
                throw BizException.badRequest("未知权限：" + code);
            }
        }
        for (String code : denies) {
            if (!catalog.contains(code)) {
                throw BizException.badRequest("未知权限：" + code);
            }
        }
        if (!java.util.Collections.disjoint(grants, denies)) {
            throw BizException.badRequest("同一权限不能同时授予和拒绝");
        }
        jdbc.update("DELETE FROM sys_user_permission WHERE tenant_id = ? AND user_id = ?",
                tenant(), userId);
        for (String code : grants) {
            insert(userId, code, "GRANT");
        }
        for (String code : denies) {
            insert(userId, code, "DENY");
        }
    }

    private void insert(Long userId, String permission, String effect) {
        jdbc.update("""
                INSERT INTO sys_user_permission (id, tenant_id, user_id, permission, effect)
                VALUES (?, ?, ?, ?, ?)
                """, IdWorker.getId(), tenant(), userId, permission, effect);
    }

    private Set<String> clean(List<String> values) {
        Set<String> result = new LinkedHashSet<>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                result.add(value.trim());
            }
        }
        return result;
    }

    private void requireUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BizException.notFound("用户不存在");
        }
    }

    private Long tenant() {
        return TenantContext.getOrDefault();
    }
}
