package com.huagong.erp.platform.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.PasswordPolicy;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.dept.service.DeptScopeService;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import com.huagong.erp.platform.post.entity.SysPost;
import com.huagong.erp.platform.post.mapper.SysPostMapper;
import com.huagong.erp.platform.role.entity.SysRole;
import com.huagong.erp.platform.role.mapper.SysRoleMapper;
import com.huagong.erp.platform.user.dto.ResetPasswordRequest;
import com.huagong.erp.platform.user.dto.UserCreateRequest;
import com.huagong.erp.platform.user.dto.UserQuery;
import com.huagong.erp.platform.user.dto.UserUpdateRequest;
import com.huagong.erp.platform.user.dto.UserView;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import com.huagong.erp.platform.user.mapper.SysUserRoleMapper;
import com.huagong.erp.platform.user.mapper.UserRoleRow;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final SysUserMapper userMapper;
    private final SysTenantMapper tenantMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysDeptMapper deptMapper;
    private final SysPostMapper postMapper;
    private final HrEmployeeMapper employeeMapper;
    private final DeptScopeService deptScopeService;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    /** Minimal user options for dropdowns; never selects password hashes or contact details. */
    public List<com.huagong.erp.platform.user.dto.UserOption> options() {
        return userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                        .select(SysUser::getId, SysUser::getUsername, SysUser::getRealName,
                                SysUser::getDeptId, SysUser::getStatus)
                        .orderByAsc(SysUser::getRealName)
                        .last("limit 1000"))
                .stream()
                .map(u -> new com.huagong.erp.platform.user.dto.UserOption(
                        u.getId(), u.getUsername(), u.getRealName(), u.getDeptId(), u.getStatus()))
                .toList();
    }

    public PageResult<UserView> page(UserQuery query) {
        var wrapper = Wrappers.<SysUser>lambdaQuery();
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getRealName, keyword)
                    .or().like(SysUser::getPhone, keyword));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        if (query.getDeptId() != null) {
            Set<Long> deptIds = deptScopeService.descendantIds(query.getDeptId());
            if (deptIds.isEmpty()) {
                wrapper.eq(SysUser::getId, -1L);
            } else {
                wrapper.in(SysUser::getDeptId, deptIds);
            }
        }
        wrapper.orderByDesc(SysUser::getCreatedAt).orderByDesc(SysUser::getId);

        Page<SysUser> page = userMapper.selectPage(query.toPage(), wrapper);
        return new PageResult<>(toViews(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public UserView view(Long id) {
        return toViews(List.of(requireUser(id))).get(0);
    }

    @Transactional
    public Long create(UserCreateRequest request) {
        Long exists = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, request.username()));
        if (exists != null && exists > 0) {
            throw BizException.conflict("用户名已存在");
        }

        PasswordPolicy.validate(request.password());
        SysTenant tenant = tenantMapper.selectById(TenantContext.getOrDefault());
        if (tenant != null && tenant.getMaxUsers() != null && tenant.getMaxUsers() > 0) {
            Long users = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery());
            if (users != null && users >= tenant.getMaxUsers()) {
                throw BizException.conflict("租户用户数已达上限：" + tenant.getMaxUsers());
            }
        }
        SysUser user = new SysUser();
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setMustChangePassword(1);
        user.setRealName(request.realName());
        user.setNickname(request.nickname());
        user.setPhone(request.phone());
        user.setEmail(request.email());
        user.setDeptId(request.deptId());
        user.setPostId(request.postId());
        user.setStatus(request.status() == null ? 1 : request.status());
        userMapper.insert(user);

        assignRoles(user.getId(), request.roleIds());
        assignCompanies(user.getId(), request.companyIds());
        return user.getId();
    }

    @Transactional
    public void update(Long id, UserUpdateRequest request) {
        SysUser user = requireUser(id);
        assertSuperManageAllowed(user);
        user.setRealName(request.realName());
        user.setNickname(request.nickname());
        user.setPhone(request.phone());
        user.setEmail(request.email());
        user.setDeptId(request.deptId());
        user.setPostId(request.postId());
        if (request.status() != null) {
            user.setStatus(request.status());
        }
        userMapper.updateById(user);

        if (request.roleIds() != null) {
            assignRoles(id, request.roleIds());
        }
        if (request.companyIds() != null) {
            assignCompanies(id, request.companyIds());
        }
    }

    @Transactional
    public void delete(Long id) {
        SysUser user = requireUser(id);
        LoginUser current = CurrentUser.require();
        if (Objects.equals(id, current.id())) {
            throw BizException.conflict("不能删除当前登录用户");
        }
        if ("admin".equals(user.getUsername())) {
            throw BizException.conflict("内置管理员不能删除");
        }
        userMapper.deleteById(id);
        userRoleMapper.deleteByUserId(id);
    }

    @Transactional
    public void updateStatus(Long id, Integer status) {
        SysUser user = requireUser(id);
        assertSuperManageAllowed(user);
        LoginUser current = CurrentUser.require();
        if (Objects.equals(id, current.id()) && Integer.valueOf(0).equals(status)) {
            throw BizException.conflict("不能停用当前登录用户");
        }
        user.setStatus(status);
        userMapper.updateById(user);
    }

    @Transactional
    public void resetPassword(Long id, ResetPasswordRequest request) {
        SysUser target = requireUser(id);
        assertSuperManageAllowed(target);
        PasswordPolicy.validate(request.password());
        SysUser user = requireUser(id);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setMustChangePassword(1);
        userMapper.updateById(user);
    }

    public List<Long> roleIds(Long id) {
        requireUser(id);
        return userRoleMapper.selectRoleIds(id);
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("用户不存在");
        }
        return user;
    }

    private void assertSuperManageAllowed(SysUser target) {
        boolean targetIsSuper = "admin".equals(target.getUsername()) || hasSuperRole(target.getId());
        if (targetIsSuper && !CurrentUser.require().roles().contains("R_SUPER")) {
            throw new BizException(com.huagong.erp.common.exception.ErrorCode.FORBIDDEN,
                    "超级管理员账号仅允许超管维护，请本人登录后修改密码");
        }
    }

    private boolean hasSuperRole(Long userId) {
        List<Long> ids = userRoleMapper.selectRoleIds(userId);
        if (ids == null || ids.isEmpty()) {
            return false;
        }
        return roleMapper.selectBatchIds(ids).stream().anyMatch(r -> "R_SUPER".equals(r.getCode()));
    }

    private void assignRoles(Long userId, List<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            userRoleMapper.deleteByUserId(userId);
            return;
        }
        List<Long> distinct = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            userRoleMapper.deleteByUserId(userId);
            return;
        }
        if (!CurrentUser.require().roles().contains("R_SUPER")) {
            boolean grantsSuper = roleMapper.selectBatchIds(distinct).stream()
                    .anyMatch(r -> "R_SUPER".equals(r.getCode()));
            if (grantsSuper) {
                throw new BizException(com.huagong.erp.common.exception.ErrorCode.FORBIDDEN,
                        "只有超级管理员可以授予超级管理员角色");
            }
        }
        userRoleMapper.deleteByUserId(userId);
        List<SysRole> roles = roleMapper.selectBatchIds(distinct);
        if (roles.size() != distinct.size()) {
            throw BizException.badRequest("存在无效的角色");
        }
        for (Long roleId : distinct) {
            userRoleMapper.insert(userId, roleId);
        }
    }

    private void assignCompanies(Long userId, List<Long> companyIds) {
        Long tenantId = TenantContext.getOrDefault();
        List<Long> all = jdbc.queryForList(
                "SELECT id FROM sys_company WHERE tenant_id = ? AND deleted_at IS NULL",
                Long.class, tenantId);
        List<Long> target = companyIds == null || companyIds.isEmpty()
                ? all
                : companyIds.stream().filter(Objects::nonNull).distinct().toList();
        if (!all.containsAll(target)) {
            throw BizException.badRequest("存在无效的公司");
        }
        jdbc.update("DELETE FROM sys_user_company WHERE user_id = ?", userId);
        for (Long companyId : target) {
            jdbc.update("INSERT INTO sys_user_company (tenant_id, user_id, company_id) VALUES (?,?,?)",
                    tenantId, userId, companyId);
        }
    }

    private List<UserView> toViews(List<SysUser> users) {
        if (users.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = users.stream().map(SysUser::getId).toList();
        Map<Long, List<Long>> roleIdsByUser = userRoleMapper.selectByUserIds(userIds).stream()
                .collect(Collectors.groupingBy(UserRoleRow::getUserId,
                        Collectors.mapping(UserRoleRow::getRoleId, Collectors.toList())));
        Set<Long> roleIds = roleIdsByUser.values().stream().flatMap(List::stream).collect(Collectors.toSet());
        Map<Long, SysRole> roles = roleIds.isEmpty()
                ? Map.of()
                : roleMapper.selectBatchIds(roleIds).stream()
                        .collect(Collectors.toMap(SysRole::getId, role -> role));

        Set<Long> deptIds = users.stream().map(SysUser::getDeptId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysDept> depts = deptIds.isEmpty()
                ? Map.of()
                : deptMapper.selectBatchIds(deptIds).stream()
                        .collect(Collectors.toMap(SysDept::getId, dept -> dept));
        Set<Long> postIds = users.stream().map(SysUser::getPostId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, SysPost> posts = postIds.isEmpty()
                ? Map.of()
                : postMapper.selectBatchIds(postIds).stream()
                        .collect(Collectors.toMap(SysPost::getId, post -> post));

        String placeholders = userIds.stream().map(id -> "?").collect(Collectors.joining(","));
        Map<Long, List<Long>> companyIdsByUser = jdbc.queryForList(
                        "SELECT user_id, company_id FROM sys_user_company WHERE user_id IN (" + placeholders + ")",
                        userIds.toArray())
                .stream()
                .collect(Collectors.groupingBy(
                        row -> ((Number) row.get("user_id")).longValue(),
                        Collectors.mapping(row -> ((Number) row.get("company_id")).longValue(),
                                Collectors.toList())));

        Map<Long, HrEmployee> employeesByUser = employeeMapper.selectList(
                        Wrappers.<HrEmployee>lambdaQuery().in(HrEmployee::getUserId, userIds))
                .stream()
                .collect(Collectors.toMap(HrEmployee::getUserId, employee -> employee, (a, b) -> a));

        return users.stream().map(user -> new UserView(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getNickname(),
                user.getPhone(),
                user.getEmail(),
                user.getDeptId(),
                deptName(depts, user.getDeptId()),
                user.getPostId(),
                postName(posts, user.getPostId()),
                user.getStatus(),
                roleIdsByUser.getOrDefault(user.getId(), List.of()).stream()
                        .map(roles::get)
                        .filter(Objects::nonNull)
                        .sorted((a, b) -> a.getId().compareTo(b.getId()))
                        .map(role -> new UserView.RoleRef(role.getId(), role.getCode(), role.getName()))
                        .toList(),
                companyIdsByUser.getOrDefault(user.getId(), List.of()),
                employeesByUser.get(user.getId()) == null ? null : employeesByUser.get(user.getId()).getId(),
                employeesByUser.get(user.getId()) == null ? null : employeesByUser.get(user.getId()).getEmployeeNo(),
                employeesByUser.get(user.getId()) == null ? null : employeesByUser.get(user.getId()).getName(),
                user.getCreatedAt())).toList();
    }

    private static String deptName(Map<Long, SysDept> depts, Long deptId) {
        if (deptId == null) {
            return null;
        }
        SysDept dept = depts.get(deptId);
        return dept == null ? null : dept.getName();
    }

    private static String postName(Map<Long, SysPost> posts, Long postId) {
        if (postId == null) {
            return null;
        }
        SysPost post = posts.get(postId);
        return post == null ? null : post.getName();
    }
}
